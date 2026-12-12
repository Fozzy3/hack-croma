package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.web.AnalisisController;
import com.hackcroma.shared.web.ApiErrorHandler;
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

    @Test
    void contratoQueNoEstaDa404() throws Exception {
        AnalisisService service = mock(AnalisisService.class);
        when(service.contrato("CO1.PCCNTR.1")).thenReturn(Optional.empty());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AnalisisController(service))
                .setControllerAdvice(new ApiErrorHandler()).build();
        mvc.perform(get("/analisis/contratos/CO1.PCCNTR.1")).andExpect(status().isNotFound());
    }
}
