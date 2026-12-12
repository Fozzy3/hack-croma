package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.web.AnalisisController;
import com.hackcroma.analisis.infrastructure.persistence.ProveedoresWarehouse;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Entradas que llegan desde la extensión y la página: se validan antes de tocar la base. */
class AnalisisTest {

    @Test
    void elNitSeNormalizaYSoloAceptaEmpresas() {
        assertThat(AnalisisService.normalizarNit("900.123.456-7")).isEqualTo("900123456");
        assertThat(AnalisisService.normalizarNit("9001234567")).isEqualTo("900123456");
        assertThat(AnalisisService.normalizarNit("800123456")).isEqualTo("800123456");
        // una cédula no es un NIT de empresa: no se consulta (Ley 1581)
        assertThatThrownBy(() -> AnalisisService.normalizarNit("1077975304")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AnalisisService.normalizarNit("")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void idsDeContratoYAvisoValidos() {
        assertThat(AnalisisService.validarContrato(" co1.pccntr.6851520 ")).isEqualTo("CO1.PCCNTR.6851520");
        assertThat(AnalisisService.validarContrato("S1-9296788")).isEqualTo("S1-9296788");
        assertThat(AnalisisService.validarAviso("CO1.NTC.123456")).isEqualTo("CO1.NTC.123456");
        assertThatThrownBy(() -> AnalisisService.validarContrato("1; DROP TABLE x")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sinWarehouseConfiguradoResponde503YConIdMaloResponde400() throws Exception {
        AnalisisService service = new AnalisisService(new AnalisisDb("", "", ""));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AnalisisController(service))
                .setControllerAdvice(new ApiErrorHandler()).build();
        mvc.perform(get("/analisis/contratos/CO1.PCCNTR.1"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").isNotEmpty());
        mvc.perform(get("/analisis/contratos/no-es-un-id")).andExpect(status().isBadRequest());
    }

    private static Map<String, Object> contrato(String nit, String departamento, String municipio, String modalidad, Integer valor) {
        Map<String, Object> c = new HashMap<>();
        c.put("nit_entidad", nit);
        c.put("departamento", departamento);
        c.put("municipio", municipio);
        c.put("modalidad", modalidad);
        c.put("valor", valor == null ? null : BigDecimal.valueOf(valor));
        c.put("menciona_fondo_milagro", municipio == null);
        return c;
    }

    @Test
    void losContratosDelSismoSeLeenUnaVezYSeResumenAqui() {
        AnalisisDb db = mock(AnalisisDb.class);
        when(db.list(contains("v_contratos_sismo"), any())).thenReturn(List.of(
                contrato("1", "CALDAS", "Manizales", "Contratación directa", 60),
                contrato("2", "RISARALDA", "Pereira", "Mínima cuantía", 30),
                contrato("1", "CALDAS", null, "Contratación Directa (con ofertas)", 10),
                contrato("3", null, "Cali", null, null)));
        AnalisisService service = new AnalisisService(db);

        Map<String, Object> todos = service.sismo(null, 2, 1);
        assertThat(todos.get("resumen")).isEqualTo(Map.of("contratos", 4, "valor", new BigDecimal(100), "entidades", 3L,
                "fraccion_directa", new BigDecimal("0.7000"), "sin_municipio", 1L, "mencionan_fondo_milagro", 1L));
        assertThat((List<?>) todos.get("contratos")).hasSize(2);
        assertThat(((List<Map<String, Object>>) todos.get("por_departamento")).get(0))
                .isEqualTo(Map.of("departamento", "CALDAS", "contratos", 2, "valor", new BigDecimal(70)));

        Map<String, Object> caldas = service.sismo(" caldas ", 50, 0);
        assertThat((List<?>) caldas.get("contratos")).hasSize(2);
        assertThat((List<?>) caldas.get("por_departamento")).hasSize(3);
        assertThat((List<?>) service.sismo(null, 50, 99).get("contratos")).isEmpty();
        verify(db, times(1)).list(contains("v_contratos_sismo"), any());
    }

    @Test
    void sinFechaDeMatriculaNoDiceQueVerificoEnElRues() {
        AnalisisDb db = mock(AnalisisDb.class);
        when(db.configurada()).thenReturn(true);
        Map<String, Object> fila = new HashMap<>(Map.of("contratos", 3, "multas", 0, "misma_direccion", 0));
        when(db.one(any(), any())).thenReturn(Optional.of(fila));
        ProveedoresWarehouse registro = new ProveedoresWarehouse(db);
        assertThat(registro.consultar("900123456").orElseThrow().fuente()).isEqualTo("SECOP");
        fila.put("fecha_matricula", "2015-01-10");
        assertThat(registro.consultar("900123456").orElseThrow().fuente()).isEqualTo("SECOP y RUES");
    }

    @Test
    void contratoQueNoEstaDa404() throws Exception {
        AnalisisService service = mock(AnalisisService.class);
        when(service.contrato("CO1.PCCNTR.1")).thenReturn(Optional.empty());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AnalisisController(service))
                .setControllerAdvice(new ApiErrorHandler()).build();
        mvc.perform(get("/analisis/contratos/CO1.PCCNTR.1")).andExpect(status().isNotFound());
    }
}
