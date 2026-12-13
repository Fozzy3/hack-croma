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

/** Cada paso lo hace un cargo: quien contrata no confirma que llegó ni gira (docs/legal.md, «Los cargos»). */
class RolesTest extends BaseDePrueba {

    @Autowired
    private WebApplicationContext contexto;

    @Test
    void cadaRolSoloHaceLoSuyo() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
        String[][] prohibidos = {{"ordenador", "/facturas/1/pagar"}, {"ordenador", "/facturas/1/recibido"}, {"ordenador", "/rubros"},
                {"ordenador", "/rubros/mover-puntos"}, {"ordenador", "/proveedores/politica"}, {"supervisor", "/asignaciones"},
                {"coordinador", "/asignaciones"}, {"coordinador", "/facturas"}, {"coordinador", "/alertas/1/liberar"},
                {"coordinador", "/facturas/1/pagar"}, {"coordinador", "/facturas/1/recibido"}, {"coordinador", "/facturas/1/llamadas"},
                {"supervisor", "/facturas/1/pagar"}, {"tesorero", "/facturas/1/recibido"}, {"tesorero", "/asignaciones"},
                {"tesorero", "/alertas/1/liberar"}, {"tesorero", "/facturas/1/llamadas"}};
        for (String[] caso : prohibidos) {
            mvc.perform(post(caso[1]).header("X-Rol", caso[0]).contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("sin_permiso"));
        }
        mvc.perform(post("/rubros").header("X-Rol", "coordinador").contentType("application/json")
                .content("{\"nombre\":\"Salud\",\"porcentajePb\":100}")).andExpect(status().isCreated());
        mvc.perform(post("/rubros").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/rubros/cualquiera").header("X-Rol", "ordenador")).andExpect(status().isNotFound());
    }
}
