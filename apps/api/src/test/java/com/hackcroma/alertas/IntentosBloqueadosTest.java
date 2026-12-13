package com.hackcroma.alertas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.IntentosBloqueados;
import com.hackcroma.cupo.application.SimuladorFases;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.demo.application.Simulacro;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

/** El radar cuenta lo que una regla frenó, sin cambiar la respuesta, y no cuenta los simulacros. */
class IntentosBloqueadosTest extends BaseDePrueba {

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private IntentosBloqueados intentos;

    @Autowired
    private Simulacro simulacro;

    @Autowired
    private SimuladorFases simulador;

    @Autowired
    private PlatformTransactionManager transacciones;

    private MockMvc mvc;

    @BeforeEach
    void limpiar() {
        jdbc.execute("TRUNCATE intento_bloqueado RESTART IDENTITY");
        mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
    }

    private String asignacion(long cantidad, long precio) {
        return """
                {"actorId":%d,"rubroId":%d,"proveedorId":%d,"municipio":"Pereira, Risaralda","item":"Agua","unidad":"unidad",
                 "cantidad":%d,"precioUnitario":%d,"acto":"Decreto 1 de 2026"}""".formatted(estado, agua, proveedor, cantidad, precio);
    }

    @Test
    void elBloqueoSigueSiendo409YQuedaContado() throws Exception {
        // 400 M en un rubro de 300 M: C1.
        mvc.perform(post("/asignaciones").header("X-Rol", "ordenador").contentType("application/json").content(asignacion(400, M)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("tope_excedido"))
                .andExpect(jsonPath("$.regla").value("C1"))
                .andExpect(jsonPath("$.faltante").value(100 * M));

        Map<String, Object> fila = jdbc.queryForMap("SELECT * FROM intento_bloqueado");
        assertThat(fila).containsEntry("modulo", "cupo").containsEntry("tipo", "bloqueo").containsEntry("regla", "C1")
                .containsEntry("monto", 400 * M).containsEntry("actor_id", estado).containsEntry("proveedor_id", proveedor)
                .containsEntry("municipio", "Pereira, Risaralda");
    }

    @Test
    void laRetencionPorSobreprecioTambienCuentaYSigueSiendo201() throws Exception {
        mvc.perform(post("/asignaciones").header("X-Rol", "ordenador").contentType("application/json").content(asignacion(10, 3 * M)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("revision"));

        Map<String, Object> fila = jdbc.queryForMap("SELECT * FROM intento_bloqueado");
        assertThat(fila).containsEntry("tipo", "retencion").containsEntry("regla", "sobreprecio").containsEntry("monto", 30 * M);
    }

    @Test
    void sobreviveAlRollbackDelNegocio() throws Exception {
        long asignada = cupo.asignar(new SolicitudAsignacion(estado, agua, proveedor, "Pereira, Risaralda", "Agua", "unidad",
                10, M, "Decreto 1 de 2026"), "ordenador").id();
        // El actor ya contrató: retirar todo lo bloquea C10 dentro de la transacción, que se revierte.
        long compromiso = jdbc.queryForObject("SELECT id FROM compromiso ORDER BY id LIMIT 1", Long.class);
        mvc.perform(post("/compromisos/{id}/retirar", compromiso).header("X-Rol", "ordenador").contentType("application/json")
                        .content("{\"motivo\":\"Se cayó el convenio\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.regla").value("C10"));
        assertThat(jdbc.queryForObject("SELECT regla FROM intento_bloqueado", String.class)).isEqualTo("C10");

        // Y escrito desde dentro de una transacción que se revierte, también queda.
        new TransactionTemplate(transacciones).executeWithoutResult(t -> {
            intentos.bloqueo("F5", 0, "asignacion", asignada);
            t.setRollbackOnly();
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM intento_bloqueado", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT monto FROM intento_bloqueado WHERE regla = 'F5'", Long.class)).isEqualTo(10 * M);
    }

    @Test
    void niElSimulacroNiElSimuladorDeFasesCuentan() {
        simulacro.correr(esquema -> {
            intentos.bloqueo("C1", 5, null, null);
            intentos.retencion("asignacion", 1);
            return null;
        });
        simulador.simular(new SolicitudAsignacion(estado, agua, proveedor, "Pereira, Risaralda", "Agua", "unidad",
                400, M, "Decreto 1 de 2026"), com.hackcroma.shared.Movimientos.hoy());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM intento_bloqueado", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM asignacion", Long.class)).isZero();
    }

    @Test
    void elContadorSumaUnaVezPorOperacion() throws Exception {
        // La misma compra, reintentada: otro intento, los mismos pesos.
        mvc.perform(post("/asignaciones").header("X-Rol", "ordenador").contentType("application/json").content(asignacion(400, M)))
                .andExpect(status().isConflict());
        mvc.perform(post("/asignaciones").header("X-Rol", "ordenador").contentType("application/json").content(asignacion(400, M)))
                .andExpect(status().isConflict());
        mvc.perform(post("/asignaciones").header("X-Rol", "ordenador").contentType("application/json").content(asignacion(10, 3 * M)))
                .andExpect(status().isCreated());
        long retenida = jdbc.queryForObject("SELECT id FROM asignacion WHERE estado = 'revision'", Long.class);
        // La misma asignación frenada dos veces: dos intentos, un solo monto.
        intentos.bloqueo("C1", 0, "asignacion", retenida);

        mvc.perform(get("/alertas/protegido")).andExpect(status().isOk())
                .andExpect(jsonPath("$.intentos").value(4))
                .andExpect(jsonPath("$.bloqueos").value(3))
                .andExpect(jsonPath("$.retenciones").value(1))
                .andExpect(jsonPath("$.pesosProtegidos").value(430 * M))
                .andExpect(jsonPath("$.porRegla[0].nombre").value("C1"))
                .andExpect(jsonPath("$.porRegla[0].intentos").value(3))
                .andExpect(jsonPath("$.porRegla[0].pesos").value(430 * M))
                .andExpect(jsonPath("$.porMunicipio[0].nombre").value("Pereira, Risaralda"))
                .andExpect(jsonPath("$.porMunicipio[0].pesos").value(430 * M))
                .andExpect(jsonPath("$.desde").isNotEmpty());
    }
}
