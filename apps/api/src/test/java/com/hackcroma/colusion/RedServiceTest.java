package com.hackcroma.colusion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.colusion.application.ColusionService;
import com.hackcroma.colusion.application.RedService;
import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.colusion.domain.Cotizacion;
import com.hackcroma.colusion.domain.Red;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.ObjectMapper;

/** La red con la base de prueba: registro simulado, comparaciones guardadas y la caché del RUES. Sin Croma ni warehouse. */
class RedServiceTest extends BaseDePrueba {

    @Autowired
    private RedService red;

    @Autowired
    private ColusionService colusiones;

    @Autowired
    private ObjectMapper json;

    @BeforeEach
    void limpiar() {
        jdbc.execute("TRUNCATE croma_consulta, comparacion_colusion");
    }

    @Test
    void elAnilloDeLaDemoSinDatosDePersonas() {
        Red r = red.red("999.000.001", null);
        assertThat(r.raiz()).isEqualTo("999000001");
        assertThat(r.nodos()).extracting(Red.Nodo::nit).containsExactlyInAnyOrder("999000001", "999000002", "999000007", "999000008");
        assertThat(r.aristas()).hasSize(4);
        String respuesta = json.writeValueAsString(r);
        assertThat(respuesta).doesNotContain("SIM-").doesNotContain("555").doesNotContainPattern("[0-9a-f]{64}")
                .contains("mismo_representante").contains("objeto_incoherente").contains("creada_despues_sismo");
    }

    @Test
    void validaElNitYElCodigo() {
        assertThatThrownBy(() -> red.red("1020304050", null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> red.red("999000001", "tanques")).isInstanceOf(IllegalArgumentException.class);
        Red r = red.red("999000003", "24101500");
        assertThat(r.nodos()).hasSize(1);
        assertThat(r.nodos().getFirst().banderas()).as("4390 (construcción) no está en la tabla").isEmpty();
    }

    @Test
    void quienCotizoJuntoSaleDeLasComparacionesGuardadas() {
        Map<String, Long> precios = Map.of("Tanque", 100L);
        colusiones.comparar(List.of(new Cotizacion("999000003", "Techos Ejemplo S.A.S.", "Calle 1", "", precios),
                new Cotizacion("999000004", "Insumos Ejemplo S.A.S.", "Calle 2", "", Map.of("Tanque", 120L))), ROL);
        Red r = red.red("999000003", null);
        assertThat(r.nodos()).extracting(Red.Nodo::nit).containsExactly("999000003", "999000004");
        assertThat(r.aristas().getFirst().vinculos()).extracting(Red.Vinculo::tipo).containsExactly("cotizan_juntas");
    }

    @Test
    void laComparacionTraeLaQuintaSenal() {
        Colusion c = colusiones.analizar(List.of(
                new Cotizacion("999000002", "Filtros Ejemplo S.A.S.", "Calle 1", "", Map.of("Tanque", 100L)),
                new Cotizacion("999000007", "Software Ejemplo S.A.S.", "Calle 2", "", Map.of("Tanque", 90L))));
        assertThat(c.nivel()).isEqualTo("amarillo");
        assertThat(c.senales()).singleElement().satisfies(s -> {
            assertThat(s.tipo()).isEqualTo("red_vinculada");
            assertThat(s.evidencia()).isEqualTo("Según el registro, las dos empresas comparten un socio y registran el mismo teléfono.");
        });
    }

    @Test
    void lasRealesSeLiganPorLaCacheDelRues() {
        jdbc.update("""
                INSERT INTO croma_consulta (nit, fuente, respuesta, consultada_en) VALUES
                ('900000001', 'rues', ?::jsonb, now()), ('900000002', 'rues', ?::jsonb, now() - interval '3 days')""",
                rues("ACME SAS", "1020304050", "2026-09-15"), rues("BETA SAS", "1.020.304.050", "2001-01-01"));
        Red r = red.red("900000001", null);
        assertThat(r.nodos()).extracting(Red.Nodo::nit).containsExactly("900000001", "900000002");
        assertThat(r.aristas().getFirst().vinculos()).extracting(Red.Vinculo::tipo).containsExactly("mismo_representante");
        assertThat(r.nodos().getFirst().banderas()).extracting(Red.Bandera::tipo).containsExactly("creada_despues_sismo");
        assertThat(r.fuentes()).contains("RUES (Croma, caché)");
        assertThat(json.writeValueAsString(r)).doesNotContain("1020304050");

        Colusion c = colusiones.analizar(List.of(new Cotizacion("900000001", "ACME SAS", "Calle 1", "", Map.of("Tanque", 1L)),
                new Cotizacion("900000002", "BETA SAS", "Calle 2", "", Map.of("Tanque", 2L))));
        assertThat(c.senales()).extracting(Colusion.Senal::tipo).containsExactly("red_vinculada");
    }

    private static String rues(String nombre, String representante, String matricula) {
        return """
                {"found": true, "entity": {"name": "%s", "registration_date": "%s",
                 "legal_representatives": [{"document_number": "%s"}]}}""".formatted(nombre, matricula, representante);
    }
}
