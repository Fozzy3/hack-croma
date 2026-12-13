package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.shared.modo.CargosReales;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Con datos reales el cargo sale del correo de la sesión, no de lo que se elija en la página. */
@TestPropertySource(properties = {"kupo.modo-datos=real",
        "kupo.cargos=carga@ejemplo.co:*, Coordina@ejemplo.co:coordinador,ordena@ejemplo.co:ordenador,"})
class CargosRealesTest extends BaseDePrueba {

    private static final String RUBRO = "{\"nombre\":\"%s\",\"porcentajePb\":100}";

    @Autowired
    private WebApplicationContext contexto;

    private MockMvc mvc;

    @BeforeEach
    void web() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
    }

    private static MockHttpServletRequestBuilder rubro(String correo, String rol, String nombre) {
        MockHttpServletRequestBuilder p = post("/rubros").contentType(MediaType.APPLICATION_JSON).content(RUBRO.formatted(nombre));
        if (correo != null) {
            p.header("Remote-User", correo);
        }
        return rol == null ? p : p.header("X-Rol", rol);
    }

    @Test
    void soloEscribeQuienTieneEseCargo() throws Exception {
        mvc.perform(rubro("coordina@ejemplo.co", "coordinador", "Salud")).andExpect(status().isCreated());
        mvc.perform(rubro("carga@ejemplo.co", "coordinador", "Techo")).andExpect(status().isCreated());
        String[][] no = {{"cualquiera@gmail.com", "coordinador"}, {"ordena@ejemplo.co", "coordinador"}, {null, "coordinador"},
                {"coordina@ejemplo.co", null}, {"coordina@ejemplo.co", "inventado"}};
        for (String[] caso : no) {
            mvc.perform(rubro(caso[0], caso[1], "Otro")).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("sin_permiso"));
        }
        // Tampoco en las rutas que no están en la tabla de permisos.
        mvc.perform(delete("/geo/features/1").header("Remote-User", "cualquiera@gmail.com")).andExpect(status().isForbidden());
    }

    @Test
    void leerNoPideCargoPeroNadieSePoneUnoAjeno() throws Exception {
        mvc.perform(get("/actores").header("Remote-User", "cualquiera@gmail.com")).andExpect(status().isOk());
        mvc.perform(get("/actores").header("Remote-User", "cualquiera@gmail.com").header("X-Rol", "supervisor"))
                .andExpect(status().isForbidden());
    }

    @Test
    void elVecinoDelQrNoNecesitaCargo() throws Exception {
        int estado = mvc.perform(post("/entregas/confirmar/no-existe").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn().getResponse().getStatus();
        assertThat(estado).isNotEqualTo(403);
    }

    @Test
    void yoDiceElCargo() throws Exception {
        mvc.perform(get("/yo").header("Remote-User", "ordena@ejemplo.co")).andExpect(jsonPath("$.cargo").value("ordenador"));
        mvc.perform(get("/yo").header("Remote-User", "cualquiera@gmail.com")).andExpect(jsonPath("$.cargo").doesNotExist());
    }

    @Test
    void modoAvisaQuienSoloLee() throws Exception {
        mvc.perform(get("/modo").header("Remote-User", "cualquiera@gmail.com")).andExpect(jsonPath("$.soloLectura").value(true));
        mvc.perform(get("/modo").header("Remote-User", "ordena@ejemplo.co")).andExpect(jsonPath("$.soloLectura").value(false));
    }

    @Test
    void unaListaMalEscritaNoArranca() {
        assertThatThrownBy(() -> new CargosReales("ana@ejemplo.co:jefe")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CargosReales("ana@ejemplo.co")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CargosReales("ana@ejemplo.co:tesorero,ana@ejemplo.co:ordenador"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
