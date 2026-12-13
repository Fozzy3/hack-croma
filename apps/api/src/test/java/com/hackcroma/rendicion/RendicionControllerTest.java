package com.hackcroma.rendicion;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.rendicion.application.RendicionService;
import com.hackcroma.rendicion.infrastructure.web.RendicionController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class RendicionControllerTest {

    private static final String HUELLA = "a".repeat(64);

    private final RendicionService servicio = mock(RendicionService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new RendicionController(servicio))
            .setControllerAdvice(new ApiErrorHandler()).build();

    @Test
    void municipioDesconocido404() throws Exception {
        when(servicio.rendir("Gotica")).thenThrow(new NoSuchElementException("no reconozco el municipio"));
        mvc.perform(get("/rendicion/Gotica")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("no_encontrado"));
    }

    @Test
    void entradaInvalida400() throws Exception {
        when(servicio.rendir(" ")).thenThrow(new IllegalArgumentException("escribe un municipio"));
        mvc.perform(get("/rendicion/ ")).andExpect(status().isBadRequest());
        mvc.perform(get("/rendicion/audio/no-es-huella")).andExpect(status().isBadRequest());
    }

    @Test
    void audio() throws Exception {
        when(servicio.audio(HUELLA)).thenReturn(Optional.of(new byte[] {1, 2, 3}));
        mvc.perform(get("/rendicion/audio/" + HUELLA)).andExpect(status().isOk())
                .andExpect(content().contentType("audio/mpeg")).andExpect(content().bytes(new byte[] {1, 2, 3}));
        when(servicio.audio("b".repeat(64))).thenReturn(Optional.empty());
        mvc.perform(get("/rendicion/audio/" + "b".repeat(64))).andExpect(status().isNotFound());
    }
}
