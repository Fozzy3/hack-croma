package com.hackcroma.rendicion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.ai.domain.ChatModel;
import com.hackcroma.rendicion.application.RendicionService;
import com.hackcroma.rendicion.application.RendicionService.Rendicion;
import com.hackcroma.rendicion.domain.Voz;
import com.hackcroma.shared.Huella;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Rendición de Pereira contra la base de pruebas: hechos agregados, guion verificado, huella sellada y audio. */
@TestPropertySource(properties = {"ai.deepinfra.api-key=clave-de-prueba", "rendicion.maximo-rechazos=2"})
class RendicionTest extends BaseDePrueba {

    private static final String BIEN = "Rendición de cuentas de Pereira, Risaralda. En la plataforma hay 1 contrato aceptado "
            + "por 20 millones de pesos. La ciudadanía envió 3 reportes, sin verificar. Hay 100 hogares afectados.";

    @Autowired
    private RendicionService rendicion;

    @MockitoBean
    private ChatModel modelo;

    @MockitoBean
    private Voz voz;

    @BeforeEach
    void datos() {
        rendicion.olvidar();
        reset(modelo, voz);
        when(voz.sintetizar(anyString())).thenReturn(Optional.empty());
        jdbc.execute("TRUNCATE veeduria_reporte, veeduria_alerta, alerta_ayuda, entrega, lote_entregas, zona_ayuda RESTART IDENTITY CASCADE");
        asignar(proveedor, 20, M);   // «Pereira, Risaralda», 20 millones
        jdbc.update("INSERT INTO zona_ayuda (divipola, municipio, hogares, fuente) VALUES ('66001', 'Pereira', 100, 'prueba')");
        long alerta = jdbc.queryForObject("""
                INSERT INTO veeduria_alerta (municipio, departamento, tipo, reportes) VALUES ('Pereira', 'Risaralda', 'no_llego', 3)
                RETURNING id""", Long.class);
        for (int i = 0; i < 3; i++) {
            jdbc.update("""
                    INSERT INTO veeduria_reporte (alerta_id, tipo, texto, canal, resolucion, reportante, huella)
                    VALUES (?, 'no_llego', 'no llegó nada', 'telegram', 'declarado', ?, ?)""",
                    alerta, Huella.sha256("r" + i), Huella.sha256("h" + i));
        }
        // Otro municipio: no debe sumar.
        jdbc.update("INSERT INTO veeduria_alerta (municipio, departamento, tipo) VALUES ('Armenia', 'Quindío', 'otro')");
    }

    @SuppressWarnings("unchecked")
    @Test
    void hechosAgregadosSinNombres() {
        Rendicion r = rendicion.rendir("Pereira");
        assertThat(r.municipio()).isEqualTo("Pereira");
        assertThat(r.departamento()).isEqualTo("Risaralda");
        assertThat(r.divipola()).isEqualTo("66001");
        Map<String, Object> p = (Map<String, Object>) r.hechos().get("plataforma");
        assertThat(p).containsEntry("contratos", 1L).containsEntry("valor", 20 * M)
                .containsEntry("valor_texto", "20 millones de pesos");
        assertThat(r.hechos()).containsEntry("reportes_ciudadanos", 3L);
        assertThat((Map<String, Object>) r.hechos().get("alertas_abiertas")).containsEntry("ciudadanas", 1L);
        assertThat((Map<String, Object>) r.hechos().get("cobertura_ayuda")).containsEntry("hogares_afectados", 100)
                .containsEntry("entregas", 0L).containsEntry("estado", "sin_ayuda");
        assertThat((Map<String, Object>) r.hechos().get("secop")).containsEntry("disponible", false);
        // Ni el proveedor ni el texto de los reportes: solo agregados.
        assertThat(r.hechosJson()).doesNotContain("Empresa").doesNotContain("999000001").doesNotContain("no llegó nada");
    }

    @Test
    void sinModeloHablaLaPlantilla() {
        when(modelo.complete(anyList())).thenThrow(new IllegalStateException("sin red"));
        Rendicion r = rendicion.rendir("Pereira, Risaralda");
        assertThat(r.verificacion().fuente()).isEqualTo("plantilla");
        assertThat(r.verificacion().aprobada()).isTrue();
        assertThat(r.guion()).contains("1 contrato aceptado por 20 millones de pesos").contains("3 reportes");
        assertThat(r.voz()).isEqualTo("navegador");
        assertThat(r.audio()).isNull();
    }

    @Test
    void guionDelModeloVerificadoSeUsaYSeSella() {
        when(modelo.complete(anyList())).thenReturn(BIEN);
        Rendicion r = rendicion.rendir("Pereira");
        assertThat(r.verificacion().fuente()).isEqualTo("deepinfra");
        assertThat(r.verificacion().rechazadas()).isEmpty();
        assertThat(r.guion()).isEqualTo(BIEN);
        assertThat(r.huella()).isEqualTo(Huella.sha256(r.guion() + "\n" + r.hechosJson()));
        assertThat(r.pie()).contains(r.huella().substring(0, 8));
        assertThat(r.texto()).isEqualTo(r.guion() + " " + r.pie());
        assertThat(r.sellado()).isTrue();
        assertThat(jdbc.queryForList("SELECT content FROM ledger_entries WHERE content LIKE 'rendicion de cuentas%'", String.class))
                .singleElement().satisfies(c -> assertThat(c).contains("Pereira, Risaralda").contains(r.huella())
                        .matches(".* \\| estado [0-9a-f]{32}$"));

        // Mismos hechos: no se vuelve a llamar al modelo ni se sella dos veces.
        assertThat(rendicion.rendir("Pereira").huella()).isEqualTo(r.huella());
        verify(modelo, times(1)).complete(anyList());
        rendicion.olvidar();
        rendicion.rendir("Pereira");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM ledger_entries WHERE content LIKE 'rendicion de cuentas%'", Integer.class))
                .isEqualTo(1);
    }

    @Test
    void laFraseConUnaCifraInventadaSeDescarta() {
        when(modelo.complete(anyList())).thenReturn(BIEN + " Gracias al sistema se ahorraron 500 millones de pesos.");
        Rendicion r = rendicion.rendir("Pereira");
        assertThat(r.verificacion().fuente()).isEqualTo("deepinfra");
        assertThat(r.guion()).isEqualTo(BIEN).doesNotContain("500");
        assertThat(r.verificacion().rechazadas()).singleElement().satisfies(x -> {
            assertThat(x.frase()).contains("500 millones");
            assertThat(x.cifras()).containsExactly("500 millones de pesos");
        });
    }

    @Test
    void conMuchasCifrasInventadasVuelveALaPlantilla() {
        when(modelo.complete(anyList())).thenReturn("Pereira recibió 900 millones. Hubo 45 alertas. El 80 % fue directo. "
                + "Se entregaron 7.000 mercados.");
        Rendicion r = rendicion.rendir("Pereira");
        assertThat(r.verificacion().fuente()).isEqualTo("plantilla");
        assertThat(r.verificacion().plantillaPorRechazos()).isTrue();
        assertThat(r.verificacion().rechazadas()).hasSize(4);
        assertThat(r.verificacion().aprobada()).isTrue();
        assertThat(r.guion()).startsWith("Rendición de cuentas de Pereira, Risaralda.");
    }

    @Test
    void conVozConfiguradaGuardaElMp3PorHuella() {
        byte[] mp3 = {0x49, 0x44, 0x33};
        when(voz.sintetizar(anyString())).thenReturn(Optional.of(mp3));
        Rendicion r = rendicion.rendir("Pereira");
        assertThat(r.voz()).isEqualTo("elevenlabs");
        assertThat(r.audio()).isEqualTo("/rendicion/audio/" + r.huella());
        assertThat(rendicion.audio(r.huella())).contains(mp3);
        verify(voz).sintetizar(r.texto());
    }

    @Test
    void porDivipolaYErrores() {
        assertThat(rendicion.rendir("66001").municipio()).isEqualTo("Pereira");
        assertThatThrownBy(() -> rendicion.rendir("99999")).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> rendicion.rendir("Ciudad Gótica")).isInstanceOf(NoSuchElementException.class);
        assertThatThrownBy(() -> rendicion.rendir(" ")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> rendicion.rendir("x".repeat(200))).isInstanceOf(IllegalArgumentException.class);
    }
}
