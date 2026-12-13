package com.hackcroma.ciudadania;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Con datos reales la persona es el correo de su sesión de Google, sin cargo y sin clave. */
@TestPropertySource(properties = {"kupo.modo-datos=real", "kupo.cargos=jefe@ejemplo.co:*"})
class CiudadaniaRealTest extends BaseDePrueba {

    private static final String CASO = """
            {"ruta":"peticion","entidad":"Alcaldía","municipio":"Pereira","hechos":"No llegó.","pide":"Una respuesta.","urgente":false,"consentimiento":true}""";

    @Autowired
    private WebApplicationContext contexto;

    private MockMvc mvc;

    @BeforeEach
    void web() {
        jdbc.execute("TRUNCATE ciudadano RESTART IDENTITY CASCADE");
        mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
    }

    @Test
    void cadaCorreoVeSoloLoSuyoYNoHayPersonasInventadas() throws Exception {
        String numero = JsonPath.read(mvc.perform(post("/ciudadania/casos").header("Remote-User", "ana@ejemplo.co")
                        .contentType(MediaType.APPLICATION_JSON).content(CASO)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.numero");
        mvc.perform(get("/ciudadania/casos/" + numero).header("Remote-User", "ana@ejemplo.co")).andExpect(status().isOk());
        for (String otro : new String[] {"beto@ejemplo.co", "jefe@ejemplo.co"}) {
            mvc.perform(get("/ciudadania/casos/" + numero).header("Remote-User", otro)).andExpect(status().isNotFound());
            mvc.perform(get("/ciudadania/yo").header("Remote-User", otro)).andExpect(jsonPath("$.casos").isEmpty());
        }
        mvc.perform(get("/ciudadania/yo")).andExpect(status().isUnauthorized());
        mvc.perform(get("/ciudadania/yo").header("Remote-User", "demo")).andExpect(status().isUnauthorized());
        mvc.perform(post("/ciudadania/demo").header("Remote-User", "ana@ejemplo.co")).andExpect(status().isConflict());
        assertThat(jdbc.queryForList("SELECT correo_hmac FROM ciudadano", String.class)).noneMatch(h -> h.contains("@"));
    }
}
