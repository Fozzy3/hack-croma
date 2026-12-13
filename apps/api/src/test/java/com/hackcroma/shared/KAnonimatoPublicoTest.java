package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.beneficiarios.domain.Cobertura;
import com.hackcroma.geo.infrastructure.web.TresWController;
import com.hackcroma.veeduria.application.VeeduriaService;
import com.hackcroma.veeduria.application.VeeduriaService.Pedido;
import com.hackcroma.veeduria.infrastructure.web.VeeduriaController;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** Lo que se publica de veeduría, cobertura de beneficiarios y 3W no deja celdas de 1 a 4 personas. */
@TestPropertySource(properties = {"veeduria.token=token-de-prueba", "veeduria.limite-por-hora=5"})
class KAnonimatoPublicoTest extends BaseDePrueba {

    @Autowired
    private VeeduriaService veeduria;

    @Autowired
    private VeeduriaController controlador;

    @BeforeEach
    void limpiar() {
        jdbc.execute("TRUNCATE veeduria_reporte, veeduria_alerta RESTART IDENTITY CASCADE");
    }

    @Test
    void laVeeduriaPorMunicipioOcultaMenosDeCinco() {
        for (int i = 1; i <= 6; i++) {
            veeduria.reportar(new Pedido("no llegó nada", 4.80123, -75.72345, null, "telegram", "vecino-" + i));
        }
        veeduria.reportar(new Pedido("me cobraron por el mercado", 4.80123, -75.72345, null, "telegram", "vecino-1"));
        veeduria.reportar(new Pedido("no llegó nada", null, null, "Armenia, Quindío", "telegram", "vecino-9"));

        Map<String, Map<String, Object>> porMunicipio = new LinkedHashMap<>();
        controlador.municipios().forEach(m -> porMunicipio.put((String) m.get("municipio"), m));
        Map<String, Object> pereira = porMunicipio.get("Pereira");
        assertThat(pereira.get("reportes")).isEqualTo(7L);
        assertThat(pereira.get("vecinos")).isEqualTo(6L);
        // Un solo tipo oculto (cobro, 1) arrastra al otro: 7 - 6 lo despejaría.
        assertThat(pereira.get("tipos")).isEqualTo(Map.of("no_llego", "≥5", "cobro_indebido", "<5"));
        Map<String, Object> armenia = porMunicipio.get("Armenia");
        assertThat(armenia.get("reportes")).isEqualTo("<5");
        assertThat(armenia.get("vecinos")).isEqualTo("<5");

        assertThat(controlador.alertas()).allSatisfy(a -> {
            Object vecinos = a.get("vecinos");
            assertThat(vecinos instanceof String || ((Number) vecinos).longValue() >= 5).isTrue();
        });
        // El servicio sigue con el número real para las reglas internas.
        assertThat(veeduria.porMunicipio()).anySatisfy(m -> assertThat(m.get("reportes")).isEqualTo(1L));
    }

    @Test
    void laCoberturaPorVeredaOcultaEntregasYElIndice() {
        Cobertura chica = new Cobertura("66001", "Pereira", "Vereda Chica", 4.8, -75.7, 10, 3, 2, 1, Cobertura.indice(3, 10),
                Cobertura.clasificar(3, 10), false);
        Cobertura.Publica p = chica.publica();
        assertThat(p.entregas()).isEqualTo("<5");
        assertThat(p.atendidos()).isEqualTo("<5");
        assertThat(p.duplicados()).isEqualTo("<5");
        assertThat(p.indice()).as("con los hogares despejaría las entregas").isNull();
        assertThat(p.protegida()).isTrue();

        Cobertura grande = new Cobertura("66001", "Pereira", "Vereda Grande", 4.8, -75.7, 40, 48, 30, 0, Cobertura.indice(48, 40),
                Cobertura.clasificar(48, 40), false);
        assertThat(grande.publica().entregas()).isEqualTo(48L);
        assertThat(grande.publica().duplicados()).isEqualTo(0L);
        assertThat(grande.publica().indice()).isEqualTo(1.2);
        assertThat(grande.publica().protegida()).isFalse();
    }

    @Test
    void el3wOcultaLasEntregasPorActorYMunicipio() {
        List<Map<String, Object>> actividades = new ArrayList<>(List.of(
                new LinkedHashMap<>(Map.of("quien", "ONG A", "fuente", "entrega", "cantidad", 12L)),
                new LinkedHashMap<>(Map.of("quien", "ONG B", "fuente", "entrega", "cantidad", 2L)),
                new LinkedHashMap<>(Map.of("quien", "ONG C", "fuente", "entrega", "cantidad", 7L)),
                new LinkedHashMap<>(Map.of("quien", "Alcaldía", "fuente", "asignacion", "cantidad", 3L))));
        Map<String, Object> municipio = new LinkedHashMap<>(Map.of("municipio", "Pereira", "entregas", 21L, "actividades", actividades));
        Map<String, Object> chico = new LinkedHashMap<>(Map.of("municipio", "Armenia", "entregas", 2L, "actividades",
                new ArrayList<>(List.of(new LinkedHashMap<>(Map.of("quien", "ONG A", "fuente", "entrega", "cantidad", 2L))))));
        Map<String, Object> tresW = new LinkedHashMap<>(Map.of("municipios", List.of(municipio, chico)));

        TresWController.publico(tresW);

        assertThat(municipio.get("entregas")).isEqualTo(21L);
        assertThat(actividades).extracting(a -> a.get("cantidad")).containsExactly(12L, "<5", "≥5", 3L);
        assertThat(chico.get("entregas")).isEqualTo("<5");
    }
}
