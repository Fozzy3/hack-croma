package com.hackcroma.alertas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.alertas.domain.PrecisionRegla;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** La persona que decide una alerta dice por qué, y de ahí sale la precisión de cada regla. */
class CalibracionTest extends BaseDePrueba {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private AlertaService alertas;

    @Autowired
    private LedgerService ledger;

    @Test
    void elMotivoEsObligatorioYDebeCorresponderALaDecision() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
        proveedores.inscribir(solicitud("999000002", "Calle 1"), ROL);
        long alerta = abiertas().getFirst().id();

        for (String cuerpo : List.of("{\"justificacion\":\"Sin motivo\"}",
                "{\"motivo\":\"inventado\",\"justificacion\":\"x\"}",
                "{\"motivo\":\"riesgo_confirmado\",\"justificacion\":\"Confirmar no es liberar\"}")) {
            mvc.perform(post("/alertas/{id}/liberar", alerta).header("X-Rol", "supervisor").contentType("application/json")
                    .content(cuerpo)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("datos_invalidos"));
        }
        assertThat(abiertas()).as("nada cambió").hasSize(1);

        mvc.perform(post("/alertas/{id}/liberar", alerta).header("X-Rol", "supervisor").contentType("application/json")
                .content("{\"motivo\":\"falso_positivo\",\"justificacion\":\"Es un edificio de oficinas\"}"))
                .andExpect(status().isNoContent());
        assertThat(alertas.listar().getFirst().motivo()).isEqualTo("falso_positivo");
        assertThat(ledger.chain().getLast().content()).contains("liberada", "falso_positivo");
        assertThat(ledger.verify().valid()).isTrue();

        mvc.perform(get("/alertas/precision")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("direccion_repetida"))
                .andExpect(jsonPath("$[0].descartadas").value(1))
                .andExpect(jsonPath("$[0].precision").value(0.0))
                .andExpect(jsonPath("$[0].motivos.falso_positivo").value(1));
    }

    @Test
    void laPrecisionCuentaSoloLoQueDecidioUnaPersona() {
        // Dos alertas sobre el mismo proveedor: confirmar una cierra la otra en cascada, sin motivo.
        proveedores.inscribir(new SolicitudProveedor("999000003", "Empresa doble", LocalDate.of(2015, 1, 1), "3600", "Calle 1",
                4, false, false), ROL);
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactlyInAnyOrder("direccion_repetida", "sin_beneficiarios");
        long repetida = abiertas().stream().filter(a -> a.tipo().equals("direccion_repetida")).findFirst().orElseThrow().id();
        alertas.resolver(repetida, false, "riesgo_confirmado", "Es la misma empresa con otro NIT", "supervisor");

        proveedores.inscribir(solicitud("999000004", "Calle 1"), ROL);
        alertas.resolver(abiertas().getFirst().id(), true, "justificado", "Centro empresarial", "supervisor");
        proveedores.inscribir(solicitud("999000005", "Calle 1"), ROL);

        PrecisionRegla direccion = regla("direccion_repetida");
        assertThat(direccion.confirmadas()).isEqualTo(1);
        assertThat(direccion.descartadas()).isEqualTo(1);
        assertThat(direccion.abiertas()).isEqualTo(1);
        assertThat(direccion.precision()).isEqualTo(0.5);
        assertThat(direccion.motivos()).containsEntry("riesgo_confirmado", 1L).containsEntry("justificado", 1L);

        PrecisionRegla beneficiarios = regla("sin_beneficiarios");
        assertThat(beneficiarios.confirmadas()).as("cerrada en cascada: no la decidió nadie").isZero();
        assertThat(beneficiarios.precision()).isNull();
    }

    private PrecisionRegla regla(String tipo) {
        return alertas.precision().stream().filter(p -> p.tipo().equals(tipo)).findFirst().orElseThrow();
    }

    private List<Alerta> abiertas() {
        return alertas.listar().stream().filter(a -> a.estado().equals("abierta")).toList();
    }
}
