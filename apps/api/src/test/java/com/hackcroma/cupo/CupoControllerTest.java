package com.hackcroma.cupo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.infrastructure.web.CupoController;
import com.hackcroma.shared.web.ApiErrorHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Lo que ve quien consume la API cuando algo no pasa. */
class CupoControllerTest {

    private static final String COMPLETA = """
            {"actorId":1,"rubroId":1,"proveedorId":1,"municipio":"M","item":"I","unidad":"unidad","cantidad":1,"precioUnitario":50,"acto":"A"}
            """;

    private final CupoService cupo = mock(CupoService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CupoController(cupo))
            .setControllerAdvice(new ApiErrorHandler()).build();

    @Test
    void elBloqueoDiceQueReglaFalloYCuantoFalta() throws Exception {
        when(cupo.asignar(any(), anyString()))
                .thenReturn(new Asignacion(1, 1, 1, 1L, "P", "M", "I", "unidad", 1, 50, 50, "A", null, "actor",
                        "bloqueada", "C1", 30));

        mvc.perform(asignacion(COMPLETA).header("X-Rol", "actor"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.regla").value("C1"))
                .andExpect(jsonPath("$.faltante").value(30))
                .andExpect(jsonPath("$.error").isNotEmpty());
    }

    @Test
    void siFaltanDatosRespondeUnMensajeClaro() throws Exception {
        mvc.perform(asignacion("{\"actorId\":1}").header("X-Rol", "actor"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("faltan datos o tienen un formato inválido"));
        mvc.perform(asignacion(COMPLETA))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("falta el encabezado X-Rol"));
    }

    private static MockHttpServletRequestBuilder asignacion(String cuerpo) {
        return post("/asignaciones").contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }
}
