package com.hackcroma.veeduria;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.shared.web.ApiErrorHandler;
import com.hackcroma.veeduria.application.VeeduriaService;
import com.hackcroma.veeduria.application.VeeduriaService.Recibo;
import com.hackcroma.veeduria.infrastructure.web.VeeduriaController;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** El POST es del bot: token de servicio, no X-Rol. */
class VeeduriaControllerTest {

    private static final String CUERPO = """
            {"texto":"no llegó nada","lat":4.8,"lon":-75.7,"canal":"telegram","reportante":"telegram:1"}""";

    private final VeeduriaService servicio = mock(VeeduriaService.class);

    private MockMvc mvc(String token) {
        return MockMvcBuilders.standaloneSetup(new VeeduriaController(servicio, token))
                .setControllerAdvice(new ApiErrorHandler()).build();
    }

    private ResultActions enviar(String token, String header) throws Exception {
        var pedido = post("/veeduria/reportes").contentType(MediaType.APPLICATION_JSON).content(CUERPO);
        if (header != null) {
            pedido.header("X-Veeduria-Token", header);
        }
        return mvc(token).perform(pedido);
    }

    @Test
    void sinTokenConfiguradoNoRecibe() throws Exception {
        enviar("", "lo-que-sea").andExpect(status().isServiceUnavailable());
        verify(servicio, never()).reportar(any());
    }

    @Test
    void conTokenEquivocadoOFaltante401() throws Exception {
        enviar("secreto", "otro").andExpect(status().isUnauthorized());
        enviar("secreto", null).andExpect(status().isUnauthorized());
        // X-Rol no reemplaza el token: el reporte es del bot, no de un rol de la plataforma.
        mvc("secreto").perform(post("/veeduria/reportes").contentType(MediaType.APPLICATION_JSON).content(CUERPO)
                .header("X-Rol", "supervisor")).andExpect(status().isUnauthorized());
        verify(servicio, never()).reportar(any());
    }

    @Test
    void conTokenCreaElReporte() throws Exception {
        when(servicio.reportar(any())).thenReturn(new Recibo("VC-000007", 7, 3, "no_llego", "No llegó", "Pereira",
                "Risaralda", "centroide", 4, 3, 2, 1_000_000, false, "a".repeat(64), "sin verificar"));
        enviar("secreto", "secreto").andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticket").value("VC-000007"))
                .andExpect(jsonPath("$.vecinos").value(3));
    }
}
