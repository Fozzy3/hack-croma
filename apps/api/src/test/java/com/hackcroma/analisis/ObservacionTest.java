package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.analisis.application.ObservacionService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.web.ObservacionController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Modo observación: etiquetas, caché, validación y las consultas contra un Postgres de verdad con datos de juguete. */
class ObservacionTest {

    @Test
    void elDepartamentoSeEscribeComoEnElWarehouse() {
        assertThat(ObservacionService.normalizarDepartamento(" Quindío ")).isEqualTo("QUINDIO");
        assertThat(ObservacionService.normalizarDepartamento("valle del  cauca")).isEqualTo("VALLE DEL CAUCA");
        assertThat(ObservacionService.normalizarDepartamento("")).isNull();
        assertThatThrownBy(() -> ObservacionService.normalizarDepartamento("x'; DROP TABLE y; --"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void diceQueNoBloqueaYSeGuardaUnaHora() throws Exception {
        AnalisisDb db = mock(AnalisisDb.class);
        when(db.one(contains("WITH c AS MATERIALIZED"), anyMap())).thenReturn(Optional.of(Map.of(
                "grupos", 1L,
                "fraccionamiento", "[{\"nit_entidad\":\"890000001\",\"contratos\":3}]",
                "municipios", "[]")));
        when(db.list(contains("v_concentracion_proveedor"), anyMap())).thenReturn(List.of());
        ObservacionService servicio = new ObservacionService(db);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ObservacionController(servicio))
                .setControllerAdvice(new ApiErrorHandler()).build();

        mvc.perform(get("/analisis/observacion").param("departamento", "Quindío"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modo").value("observacion"))
                .andExpect(jsonPath("$.etiqueta").value("Observación: no bloquea"))
                .andExpect(jsonPath("$.departamento").value("QUINDIO"))
                .andExpect(jsonPath("$.fraccionamiento[0].contratos").value(3))
                .andExpect(jsonPath("$.control_preventivo").isNotEmpty());
        mvc.perform(get("/analisis/observacion").param("departamento", "quindio")).andExpect(status().isOk());
        verify(db, times(1)).one(any(), anyMap());

        mvc.perform(get("/analisis/observacion").param("departamento", "1=1")).andExpect(status().isBadRequest());
    }

    @Test
    void siLaLecturaDeContratosSeDemoraNoSeGuardaElResultado() {
        AnalisisDb db = mock(AnalisisDb.class);
        when(db.one(contains("WITH c AS MATERIALIZED"), anyMap())).thenThrow(new QueryTimeoutException("15 s"));
        when(db.list(contains("v_concentracion_proveedor"), anyMap())).thenReturn(List.of());
        ObservacionService servicio = new ObservacionService(db);

        assertThat(servicio.observar(null, 20)).containsKey("incompleto");
        servicio.observar(null, 20);
        verify(db, times(2)).one(any(), anyMap());
    }

    /** Las tres consultas corren en Postgres: esquemas core y mart de juguete en la base de pruebas, que se borran al final. */
    @Test
    void lasConsultasCorrenEnPostgres() throws Exception {
        String url = System.getenv().getOrDefault("TEST_DATABASE_URL", "jdbc:postgresql://localhost:5432/hack_test");
        String user = System.getenv().getOrDefault("POSTGRES_USER", "hack");
        String pass = System.getenv().getOrDefault("POSTGRES_PASSWORD", "hack");
        try (Connection c = DriverManager.getConnection(url, user, pass); Statement s = c.createStatement()) {
            var rs = s.executeQuery("SELECT count(*) FROM pg_namespace WHERE nspname IN ('core', 'mart')");
            rs.next();
            Assumptions.assumeTrue(rs.getInt(1) == 0, "la base de pruebas ya tiene core o mart: no se tocan");
            s.execute("""
                    CREATE SCHEMA core; CREATE SCHEMA mart;
                    CREATE TABLE core.fact_contrato (id_contrato text, nit_entidad text, entidad text, departamento text,
                      municipio text, doc_proveedor text, proveedor text, modalidad text, unspsc text, fecha_firma date,
                      valor numeric, url text);
                    CREATE TABLE core.dim_entidad (nit text, nombre text, departamento text, municipio text);
                    CREATE TABLE mart.v_concentracion_proveedor (nit_entidad text, entidad text, anno int, proveedores bigint,
                      total numeric, hhi numeric, share_top1 numeric);
                    INSERT INTO core.dim_entidad VALUES ('890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA');
                    -- Tres de mínima cuantía, mismo proveedor y clase, en septiembre: la señal.
                    INSERT INTO core.fact_contrato VALUES
                      ('CO1.PCCNTR.1', '890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA', '900000001', 'Empresa A', 'Mínima cuantía', '42131600', '2026-09-01', 20000000, 'u1'),
                      ('CO1.PCCNTR.2', '890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA', '900000001', 'Empresa A', 'Mínima cuantía', '42131601', '2026-09-05', 21000000, 'u2'),
                      ('CO1.PCCNTR.3', '890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA', '900000001', 'Empresa A', 'Contratación Mínima Cuantía', '42131602', '2026-09-09', 22000000, 'u3'),
                      ('CO1.PCCNTR.4', '890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA', '900000002', 'Empresa B', 'Contratación directa', '72101500', '2026-09-10', 2000000000, 'u4'),
                      ('CO1.PCCNTR.5', '890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA', '900000003', 'Empresa C', 'Contratación directa', '72101500', '2026-09-10', 1000000, 'u5'),
                      ('CO1.PCCNTR.6', '890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA', '900000004', 'Empresa D', 'Contratación directa', '72101500', '2026-09-10', 1000000, 'u6'),
                      ('CO1.PCCNTR.7', '890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA', '900000005', 'Empresa E', 'Contratación directa', '72101500', '2026-09-10', 1000000, 'u7'),
                      ('CO1.PCCNTR.8', '890000001', 'Alcaldía de prueba', 'QUINDIO', 'ARMENIA', NULL, 'Persona natural', 'Mínima cuantía', '42131600', '2026-09-02', 9000000, 'u8'),
                      ('CO1.PCCNTR.9', '891000001', 'Gobernación', 'RISARALDA', 'PEREIRA', '900000001', 'Empresa A', 'Mínima cuantía', '42131600', '2026-09-02', 9000000, 'u9');
                    INSERT INTO mart.v_concentracion_proveedor VALUES
                      ('890000001', 'Alcaldía de prueba', EXTRACT(year FROM current_date)::int, 5, 2066000000, 9400, 0.968);
                    """);
        }
        AnalisisDb db = new AnalisisDb(url, user, pass);
        try {
            Map<String, Object> r = new ObservacionService(db).observar("Quindío", 10);
            assertThat(r).doesNotContainKey("incompleto");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> frac = (List<Map<String, Object>>) r.get("fraccionamiento");
            assertThat(frac).hasSize(1);
            assertThat(frac.getFirst()).containsEntry("doc_proveedor", "900000001").containsEntry("contratos", 3)
                    .containsEntry("clase", "421316");
            assertThat((List<?>) frac.getFirst().get("ids_contrato")).hasSize(3);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> municipios = (List<Map<String, Object>>) r.get("concentracion_municipio");
            assertThat(municipios).singleElement().satisfies(m -> {
                assertThat(m).containsEntry("municipio", "ARMENIA").containsEntry("doc_proveedor_top", "900000002");
                assertThat(((Number) m.get("hhi")).intValue()).isGreaterThan(9000);
            });
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> entidades = (List<Map<String, Object>>) r.get("concentracion_entidad");
            if (java.time.LocalDate.now(java.time.ZoneId.of("America/Bogota")).getYear() == 2026) {
                assertThat(entidades).singleElement().satisfies(e -> assertThat(e).containsEntry("proveedor_top", "Empresa B"));
            }
            assertThat(new ObservacionService(db).observar("Antioquia", 10).get("fraccionamiento")).isEqualTo(List.of());
        } finally {
            db.destroy();
            try (Connection c = DriverManager.getConnection(url, user, pass); Statement s = c.createStatement()) {
                s.execute("DROP SCHEMA core CASCADE; DROP SCHEMA mart CASCADE");
            }
        }
    }
}
