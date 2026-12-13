package com.hackcroma.facturas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.llamadas.application.LlamadaService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Con datos reales el pago se completa entre tres correos con cargos distintos, sin nada simulado. */
@TestPropertySource(properties = {"kupo.modo-datos=real",
        "kupo.cargos=ordena@ejemplo.co:ordenador,supervisa@ejemplo.co:supervisor,paga@ejemplo.co:tesorero"})
class PagoRealTest extends BaseDePrueba {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private AlertaService alertas;

    @Autowired
    private LlamadaService llamadas;

    @Autowired
    private LedgerService ledger;

    private MockMvc mvc;
    private long factura;

    @BeforeEach
    void facturaRecibida() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
        long contrato = asignar(proveedor, 10, M).id();
        String creada = hacer("ordena", "ordenador", "/facturas", """
                {"asignacionId":%d,"nit":"999000001","numero":"F-1","cufe":"%096x","fecha":"2026-09-20","cantidad":10,"precioUnitario":%d}"""
                .formatted(contrato, 1, M)).andExpect(status().is2xxSuccessful()).andReturn().getResponse().getContentAsString();
        factura = ((Number) JsonPath.read(creada, "$.id")).longValue();
        hacer("supervisa", "supervisor", "/facturas/" + factura + "/recibido",
                "{\"recibe\":\"Acueducto\",\"fecha\":\"2026-09-21\",\"cantidad\":10,\"soporte\":\"Remisión 1\"}")
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void elEquipoApruebaYPagaSinNadaSimulado() throws Exception {
        aprobarLaDian();
        hacer("supervisa", "supervisor", "/facturas/" + factura + "/llamadas", "{}").andExpect(status().isNoContent());
        assertThat(llamadas.listar()).singleElement().satisfies(l -> {
            assertThat(l.simulada()).isFalse();
            assertThat(l.respuesta()).isNull();
        });
        pagar().andExpect(status().is4xxClientError());

        long id = llamadas.entrante(factura).orElseThrow().id();
        hacer("supervisa", "supervisor", "/llamadas/" + id + "/respuesta", "{\"cantidad\":10}").andExpect(status().isNoContent());

        hacer("supervisa", "tesorero", "/facturas/" + factura + "/pagar", "{}").andExpect(status().isForbidden());
        hacer("ajeno", "tesorero", "/facturas/" + factura + "/pagar", "{}").andExpect(status().isForbidden());
        pagar().andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("pagada"));
        assertThat(ledger.chain()).anySatisfy(b -> assertThat(b.content()).contains("pagada", "sin verificar en la DIAN"));
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void siNadieContestaElSupervisorDecide() throws Exception {
        aprobarLaDian();
        hacer("supervisa", "supervisor", "/facturas/" + factura + "/llamadas", "{}").andExpect(status().isNoContent());
        hacer("supervisa", "supervisor", "/facturas/" + factura + "/llamadas/cerrar", "{}").andExpect(status().isNoContent());
        pagar().andExpect(status().is4xxClientError());
        liberar("sin_respuesta");
        pagar().andExpect(status().isOk());
    }

    @Test
    void sinLaAprobacionDelSupervisorNoSePaga() throws Exception {
        hacer("supervisa", "supervisor", "/facturas/" + factura + "/llamadas", "{}").andExpect(status().isBadRequest());
        pagar().andExpect(status().is4xxClientError());
        assertThat(llamadas.listar()).isEmpty();
    }

    private void aprobarLaDian() {
        liberar("dian_sin_verificar");
    }

    private void liberar(String tipo) {
        Alerta a = alertas.listar().stream().filter(x -> x.tipo().equals(tipo) && x.estado().equals("abierta")).findFirst().orElseThrow();
        alertas.resolver(a.id(), true, "La revisó el supervisor con el soporte", "supervisor");
    }

    private ResultActions pagar() throws Exception {
        return hacer("paga", "tesorero", "/facturas/" + factura + "/pagar", "{}");
    }

    private ResultActions hacer(String quien, String rol, String ruta, String cuerpo) throws Exception {
        return mvc.perform(post(ruta).header("Remote-User", quien + "@ejemplo.co").header("X-Rol", rol)
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }
}
