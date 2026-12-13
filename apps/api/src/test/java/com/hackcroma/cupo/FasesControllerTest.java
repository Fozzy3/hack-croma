package com.hackcroma.cupo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.cupo.application.FasesUrgencia;
import com.hackcroma.cupo.application.SimuladorFases;
import com.hackcroma.cupo.domain.Fase;
import com.hackcroma.cupo.infrastructure.web.FasesController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Lo que ve la página del cupo: la fase de una fecha y la simulación por día de la emergencia. */
class FasesControllerTest {

    private static final LocalDate SISMO = LocalDate.of(2026, 8, 10);

    private final FasesUrgencia fases = mock(FasesUrgencia.class);
    private final SimuladorFases simulador = mock(SimuladorFases.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FasesController(fases, simulador))
            .setControllerAdvice(new ApiErrorHandler()).build();

    @Test
    void laFaseDeUnaFecha() throws Exception {
        LocalDate mes8 = LocalDate.of(2027, 4, 10);
        when(fases.fase(mes8)).thenReturn(Fase.de(SISMO, mes8, Fase.Umbrales.porDefecto()));

        mvc.perform(get("/cupo/fase").param("fecha", "2027-04-10")).andExpect(status().isOk())
                .andExpect(jsonPath("$.numero").value(3))
                .andExpect(jsonPath("$.dia").value(244))
                .andExpect(jsonPath("$.topeDirecto").value(300_000_000))
                .andExpect(jsonPath("$.reforzadaMinimo").value(150))
                .andExpect(jsonPath("$.declaratoria").value("2026-08-10"))
                .andExpect(jsonPath("$.vigente").value(true));
    }

    @Test
    void elDiaDeLaEmergenciaSeVuelveFecha() throws Exception {
        LocalDate dia3 = LocalDate.of(2026, 8, 12);
        when(fases.declaratoria()).thenReturn(SISMO);
        when(simulador.simular(any(), eq(dia3))).thenReturn(new SimuladorFases.Simulacion(
                Fase.de(SISMO, dia3, Fase.Umbrales.porDefecto()), "aceptada", null, 0, null, List.of()));

        mvc.perform(post("/cupo/simular-fase").param("dia", "3").contentType(MediaType.APPLICATION_JSON).content("""
                        {"actorId":1,"rubroId":1,"proveedorId":1,"municipio":"M","item":"I","unidad":"unidad","cantidad":1,"precioUnitario":50,"acto":"A"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("aceptada"))
                .andExpect(jsonPath("$.fase.numero").value(1));
        mvc.perform(post("/cupo/simular-fase").param("dia", "5000").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }
}
