package com.hackcroma.colusion;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hackcroma.colusion.application.ColusionService;
import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.colusion.infrastructure.web.ColusionController;
import com.hackcroma.shared.web.ApiErrorHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ColusionControllerTest {

    private static final String UNA = """
            {"nit":"900000001","razonSocial":"Uno Ejemplo","direccion":"Calle 1 # 2-3","propuesta":"","precios":{"Tanque":100}}""";

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ColusionController(sinRegistro()))
            .setControllerAdvice(new ApiErrorHandler()).build();

    /** Sin base: la quinta señal (red) se prueba en RedTest y RedControllerTest. */
    private static ColusionService sinRegistro() {
        ColusionService servicio = mock(ColusionService.class);
        when(servicio.analizar(any())).thenAnswer(i -> Colusion.analizar(i.getArgument(0)));
        return servicio;
    }

    @Test
    void respondeElNivelYLaEvidencia() throws Exception {
        String otra = UNA.replace("900000001", "900000002").replace("Uno", "Dos");
        enviar("[" + UNA + "," + otra + "]").andExpect(status().isOk())
                .andExpect(jsonPath("$.nivel").value("amarillo"))
                .andExpect(jsonPath("$.senales[0].tipo").value("misma_direccion"))
                .andExpect(jsonPath("$.senales[0].proveedores[1]").value("Dos Ejemplo"));
    }

    @Test
    void aceptaElRepresentanteOpcionalYNoLoDevuelve() throws Exception {
        String una = UNA.replace("}}", "},\"representante\":\"1.020.304.050\"}");
        String otra = UNA.replace("900000001", "900000002").replace("Uno", "Dos").replace("Calle 1", "Carrera 9")
                .replace("}}", "},\"representante\":\"1020304050\"}");
        enviar("[" + una + "," + otra + "]").andExpect(status().isOk())
                .andExpect(jsonPath("$.nivel").value("amarillo"))
                .andExpect(jsonPath("$.senales[0].tipo").value("mismo_representante"))
                .andExpect(content().string(not(containsString("1020304050"))));
    }

    @Test
    void losDatosIncompletosSonErrorDeQuienConsulta() throws Exception {
        enviar("[" + UNA + "]").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").isNotEmpty());
        enviar("[" + UNA + ",null]").andExpect(status().isBadRequest());
        enviar("[" + UNA + ",{\"nit\":\"900000002\"}]").andExpect(status().isBadRequest());
    }

    private ResultActions enviar(String cuerpo) throws Exception {
        return mvc.perform(post("/analisis/colusion").contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }
}
