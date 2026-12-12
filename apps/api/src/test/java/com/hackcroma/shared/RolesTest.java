package com.hackcroma.shared;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Cada paso lo hace un rol: quien pide el gasto no lo paga ni confirma que llegó. */
class RolesTest extends BaseDePrueba {

    @Autowired
    private WebApplicationContext contexto;

    @Test
    void cadaRolSoloHaceLoSuyo() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
        String[][] prohibidos = {{"actor", "/facturas/1/pagar"}, {"actor", "/facturas/1/recibido"}, {"actor", "/rubros"},
                {"actor", "/rubros/mover-puntos"}, {"actor", "/proveedores/politica"}, {"revisor", "/asignaciones"},
                {"coordinador", "/asignaciones"}, {"coordinador", "/facturas"}, {"coordinador", "/alertas/1/liberar"}};
        for (String[] caso : prohibidos) {
            mvc.perform(post(caso[1]).header("X-Rol", caso[0]).contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("sin_permiso"));
        }
        mvc.perform(post("/rubros").header("X-Rol", "coordinador").contentType("application/json")
                .content("{\"nombre\":\"Salud\",\"porcentajePb\":100}")).andExpect(status().isCreated());
        mvc.perform(post("/rubros").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/rubros/cualquiera").header("X-Rol", "actor")).andExpect(status().isNotFound());
    }
}
