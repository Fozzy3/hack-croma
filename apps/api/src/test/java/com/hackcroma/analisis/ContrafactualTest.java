package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.analisis.application.ContrafactualService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.web.ContrafactualController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Máquina del tiempo: qué causas tiene cada contrato real, cuánto suma y que la consulta no se repite. */
class ContrafactualTest {

    private static final LocalDate CORTE = LocalDate.of(2026, 12, 12);

    private static Map<String, Object> contrato(String id, String sistema, String firma, long valor) {
        Map<String, Object> c = new HashMap<>();
        c.put("id_contrato", id);
        c.put("sistema", sistema);
        c.put("entidad", "Entidad " + id);
        c.put("departamento", "CALDAS");
        c.put("municipio", "Manizales");
        c.put("fecha_firma", firma);
        c.put("valor", BigDecimal.valueOf(valor));
        c.put("url", "https://community.secop.gov.co/" + id);
        return c;
    }

    /** Fila del SQL: todas las causas en false salvo las que se nombran. */
    private static Map<String, Object> senales(String id, Number facturado, Number pagado, String... causas) {
        Map<String, Object> s = new HashMap<>();
        s.put("id_contrato", id);
        ContrafactualService.CAUSAS.forEach(k -> s.put(k.clave(), false));
        for (String k : causas) {
            assertThat(s).containsKey(k);
            s.put(k, true);
        }
        s.put("facturado", facturado);
        s.put("pagado", pagado);
        return s;
    }

    @Test
    @SuppressWarnings("unchecked")
    void cuentaRetenidosMontoCausasYSolapamiento() {
        List<Map<String, Object>> base = List.of(
                contrato("A", "SECOP II", "2026-08-20", 1_000),
                contrato("B", "SECOP II", "2026-09-01", 500),
                contrato("C", "SECOP II", "2026-09-02", 300),
                contrato("D", "SECOP II", "2026-09-03", 200));
        List<Map<String, Object>> filas = List.of(
                senales("A", new BigDecimal("400.4"), 250.0, "precio_atipico", "empresa_reciente"),
                senales("B", null, null, "cufe_duplicado"),
                senales("C", 350, 100L, "facturado_mayor_contrato"),
                senales("D", null, null));

        Map<String, Object> r = ContrafactualService.resumir(base, filas, CORTE);

        assertThat(r.get("universo")).isEqualTo(Map.of("contratos", 4, "valor", new BigDecimal(2000),
                "facturado", new BigDecimal(750), "pagado", new BigDecimal(350), "contratos_con_pagos", 2));
        Map<String, Object> ret = (Map<String, Object>) r.get("retenidos");
        assertThat(ret.get("contratos")).isEqualTo(3);
        assertThat(ret.get("valor")).isEqualTo(new BigDecimal(1800));
        assertThat(ret.get("pagado")).isEqualTo(new BigDecimal(350));
        assertThat(ret.get("fraccion_valor")).isEqualTo(new BigDecimal("0.9000"));
        assertThat(ret.get("con_dos_o_mas_causas")).isEqualTo(Map.of("contratos", 1, "valor", new BigDecimal(1000),
                "facturado", new BigDecimal(400), "pagado", new BigDecimal(250), "contratos_con_pagos", 1));

        List<Map<String, Object>> porCausa = (List<Map<String, Object>>) r.get("por_causa");
        assertThat(porCausa).hasSize(ContrafactualService.CAUSAS.size());
        Map<String, Object> precio = porCausa.stream().filter(c -> c.get("causa").equals("precio_atipico")).findFirst().orElseThrow();
        assertThat(precio.get("contratos")).isEqualTo(1);
        assertThat(precio.get("solo_esta_causa")).isEqualTo(0);
        Map<String, Object> cufe = porCausa.stream().filter(c -> c.get("causa").equals("cufe_duplicado")).findFirst().orElseThrow();
        assertThat(cufe.get("valor")).isEqualTo(new BigDecimal(500));
        assertThat(cufe.get("solo_esta_causa")).isEqualTo(1);
        assertThat(cufe.get("control")).asString().contains("F1");

        assertThat((List<Map<String, Object>>) r.get("por_numero_de_causas")).extracting(m -> m.get("causas"), m -> m.get("contratos"))
                .containsExactly(org.assertj.core.groups.Tuple.tuple(1, 2), org.assertj.core.groups.Tuple.tuple(2, 1));

        List<Map<String, Object>> top = (List<Map<String, Object>>) r.get("contratos");
        assertThat(top).extracting(m -> m.get("id_contrato")).containsExactly("A", "B", "C");
        assertThat(top.get(0).get("causas")).isEqualTo(List.of("precio_atipico", "empresa_reciente"));
        // solo hechos del contrato: ni proveedor ni calificativos
        assertThat(top.get(0)).doesNotContainKey("proveedor");
        assertThat(r.get("metodologia")).asString().doesNotContain("corrupto").contains("Ninguna causa afirma que haya fraude");
        assertThat((List<?>) r.get("no_aplicadas")).isNotEmpty();
    }

    @Test
    void unIdRepetidoEnElWarehouseNoDuplicaElContrato() {
        Map<String, Object> r = ContrafactualService.resumir(List.of(contrato("A", "SECOP II", "2026-08-20", 100)),
                List.of(senales("A", null, null, "multas_secop"), senales("A", null, null, "direccion_repetida")), CORTE);
        assertThat(((Map<?, ?>) r.get("retenidos")).get("contratos")).isEqualTo(1);
        assertThat(((Map<?, ?>) ((List<?>) r.get("contratos")).get(0)).get("causas"))
                .isEqualTo(List.of("direccion_repetida", "multas_secop"));
    }

    @Test
    void laFechaDeCorteVaDelSismoAHoy() {
        LocalDate hoy = LocalDate.of(2026, 12, 12);
        assertThat(ContrafactualService.leerCorte(null, hoy)).isEqualTo(hoy);
        assertThat(ContrafactualService.leerCorte(" 2026-10-01 ", hoy)).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThatThrownBy(() -> ContrafactualService.leerCorte("2026-08-09", hoy)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ContrafactualService.leerCorte("2026-12-13", hoy)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ContrafactualService.leerCorte("12/10/2026", hoy)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void soloSecopIIFirmadosHastaElCorteYLaConsultaSeGuarda() {
        AnalisisDb db = mock(AnalisisDb.class);
        when(db.list(contains("v_contratos_sismo"), any())).thenReturn(List.of(
                contrato("A", "SECOP II", "2026-08-20", 100),
                contrato("S1-9", "SECOP I", "2026-08-20", 900),
                contrato("Z", "SECOP II", "2026-10-15", 50)));
        when(db.list(contains("WITH c AS MATERIALIZED"), anyMap())).thenReturn(List.of(senales("A", 10, 5, "precio_atipico")));
        ContrafactualService servicio = new ContrafactualService(new AnalisisService(db), db);

        Map<String, Object> r = servicio.calcular("2026-10-01");
        assertThat(((Map<?, ?>) r.get("universo")).get("contratos")).isEqualTo(1);
        assertThat(((Map<?, ?>) r.get("retenidos")).get("valor")).isEqualTo(new BigDecimal(100));
        verify(db).list(contains("WITH c AS MATERIALIZED"), argThat((Map<String, ?> p) ->
                p.get("ids").equals(List.of("A")) && p.get("corte").equals("2026-10-01") && p.get("sismo").equals("2026-08-10")));

        servicio.calcular("2026-10-01");
        verify(db, times(1)).list(contains("WITH c AS MATERIALIZED"), anyMap());
        verify(db, times(1)).list(contains("v_contratos_sismo"), any());
    }

    @Test
    void cadaCausaTieneSuColumnaEnElSql() {
        ContrafactualService.CAUSAS.forEach(k -> assertThat(sql()).contains(" AS " + k.clave()));
    }

    private static String sql() {
        try {
            var f = ContrafactualService.class.getDeclaredField("SQL_SENALES");
            f.setAccessible(true);
            return (String) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void sinWarehouseResponde503YConCorteMaloResponde400() throws Exception {
        AnalisisDb db = new AnalisisDb("", "", "");
        ContrafactualService servicio = new ContrafactualService(new AnalisisService(db), db);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new ContrafactualController(servicio))
                .setControllerAdvice(new ApiErrorHandler()).build();
        mvc.perform(get("/analisis/contrafactual"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").isNotEmpty());
        mvc.perform(get("/analisis/contrafactual").param("corte", "ayer")).andExpect(status().isBadRequest());
    }

    @Test
    void sinContratosNoConsultaLasSenales() {
        AnalisisDb db = mock(AnalisisDb.class);
        when(db.list(contains("v_contratos_sismo"), any())).thenReturn(List.of());
        new ContrafactualService(new AnalisisService(db), db).calcular(null);
        verify(db, never()).list(contains("WITH c AS MATERIALIZED"), anyMap());
    }
}
