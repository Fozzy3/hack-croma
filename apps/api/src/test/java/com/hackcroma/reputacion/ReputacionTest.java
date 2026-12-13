package com.hackcroma.reputacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.infrastructure.web.CupoController;
import com.hackcroma.demo.application.VozDeLaComunidad;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.reputacion.application.ReputacionService;
import com.hackcroma.reputacion.application.ReputacionService.Informe;
import com.hackcroma.reputacion.infrastructure.web.ReputacionController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

/** Lo que contestan las familias baja la reputación del proveedor y su cupo antes del próximo contrato. */
class ReputacionTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);

    @Autowired
    private ReputacionService reputacion;

    @Autowired
    private LlamadaService llamadas;

    @Autowired
    private FacturaService facturas;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private CupoController cupoController;

    @Autowired
    private ReputacionController reputacionController;

    @Autowired
    private VozDeLaComunidad demo;

    @Test
    void tresRespuestasMalasBajanElCupoYElSiguienteContratoSeBloqueaConP3() throws Exception {
        // Tres entregas de 10 (2 por familia), recibidas y con su ronda de llamadas. Las simuladas confirman.
        long f1 = recibida(1);
        long f2 = recibida(2);
        long f3 = recibida(3);
        llamadas.lanzar(f1, ROL);
        llamadas.lanzar(f2, ROL);
        llamadas.lanzar(f3, new LlamadaService.Atributo("marca", "Cristal"), ROL);
        assertThat(reputacion.puntaje(proveedor)).isEqualTo(100);
        assertThat(reputacion.maximoSiguiente(proveedor)).as("con 100 no hay recorte").isNull();

        llamadas.responder(enVivo(f1), new Llamada.Reporte(null, 0L, null));           // no llegó: −15
        assertThat(reputacion.puntaje(proveedor)).isEqualTo(85);
        llamadas.responder(enVivo(f2), new Llamada.Reporte(null, 1L, null));           // llegó la mitad: −10
        llamadas.responder(enVivo(f3), new Llamada.Reporte(null, 2L, "Postobón"));     // otra marca: −8
        assertThat(reputacion.puntaje(proveedor)).isEqualTo(67);

        // Base: el contrato más grande que ya le aceptaron (10 M); con 67 puntos, el 78,33 %.
        assertThat(reputacion.maximoSiguiente(proveedor)).isEqualTo(7_833_000L);
        Asignacion grande = asignar(proveedor, 10, M);
        assertThat(grande.estado()).isEqualTo("bloqueada");
        assertThat(grande.regla()).isEqualTo("P3");
        assertThat(grande.faltante()).isEqualTo(2_167_000L);
        assertThat(reputacion.mensaje(proveedor)).contains("1 entrega que no llegó", "1 entrega incompleta",
                "1 entrega distinta a la facturada", "reputación 67/100", "bajó de $ 10.000.000 a $ 7.833.000");

        // Uno dentro del nuevo máximo sí pasa.
        assertThat(asignar(proveedor, 7, M).estado()).isEqualTo("aceptada");

        // Cada cambio de puntaje está sellado; la cadena sigue íntegra.
        assertThat(ledger.chain()).extracting(Block::content)
                .anySatisfy(b -> assertThat(b).contains("reputación proveedor #" + proveedor, "100 -> 85", "no_recibio"))
                .anySatisfy(b -> assertThat(b).contains("75 -> 67", "atributo_distinto", "$ 7.833.000"));
        assertThat(ledger.verify().valid()).isTrue();

        // La curva se reconstruye desde los eventos: el punto inicial, 12 confirmaciones y 3 respuestas malas.
        Informe informe = reputacion.informe("999000001");
        assertThat(informe.curva()).hasSize(16);
        assertThat(informe.curva().getLast().puntaje()).isEqualTo(67);
        assertThat(informe.reportes()).containsEntry("no_recibio", 1).containsEntry("entrega_incompleta", 1)
                .containsEntry("confirmado", 12);

        // Por la API: 409 con la regla y el mensaje de la comunidad.
        MockMvc mvc = MockMvcBuilders.standaloneSetup(cupoController, reputacionController)
                .setControllerAdvice(new ApiErrorHandler()).build();
        mvc.perform(post("/asignaciones").header("X-Rol", "ordenador").contentType(MediaType.APPLICATION_JSON).content("""
                        {"actorId":%d,"rubroId":%d,"proveedorId":%d,"municipio":"Pereira, Risaralda","item":"Agua en bloque",
                         "unidad":"unidad","cantidad":9,"precioUnitario":1000000,"acto":"Resolución 2"}""".formatted(estado, agua, proveedor)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.regla").value("P3"))
                .andExpect(jsonPath("$.codigo").value("reputacion_del_proveedor"))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("La comunidad reportó")));
        mvc.perform(get("/proveedores/999000001/reputacion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.puntaje").value(67))
                .andExpect(jsonPath("$.maximo").value(7_833_000))
                .andExpect(jsonPath("$.curva.length()").value(16));
    }

    @Test
    void laMismaLlamadaCuentaUnaSolaVez() {
        long f = recibida(1);
        llamadas.lanzar(f, ROL);
        long llamada = enVivo(f);
        llamadas.responder(llamada, new Llamada.Reporte(null, 0L, null));
        reputacion.alResponder(llamada, ROL);
        assertThat(reputacion.puntaje(proveedor)).isEqualTo(85);
    }

    @Test
    void elReporteCiudadanoPesaPocoYSoloDondeTieneContratos() {
        asignar(proveedor, 10, M);
        reputacion.alReporteCiudadano(1, "no_llego", m -> m.startsWith("Pereira"));
        reputacion.alReporteCiudadano(2, "otro", m -> m.startsWith("Pereira"));
        reputacion.alReporteCiudadano(3, "no_llego", m -> m.startsWith("Armenia"));
        assertThat(reputacion.puntaje(proveedor)).isEqualTo(98);
        assertThat(ledger.chain()).extracting(Block::content)
                .anySatisfy(b -> assertThat(b).contains("veeduria no_llego reporte #1", "100 -> 98"));
    }

    @Test
    void enCriticoNoContrataAbreAlertaYSoloElRevisorLoRehabilita() {
        long f = recibida(1);
        // Ya venía con 55 (otros eventos); las cuatro simuladas confirman (+4) y una familia dice que no llegó (−15).
        jdbc.update("""
                INSERT INTO reputacion_evento (proveedor_id, origen, tipo, delta, puntaje, detalle)
                VALUES (?, 'revisor', 'prueba', -45, 55, 'punto de partida de la prueba')""", proveedor);
        llamadas.lanzar(f, ROL);
        llamadas.responder(enVivo(f), new Llamada.Reporte(null, 0L, null));

        assertThat(reputacion.puntaje(proveedor)).isEqualTo(44);
        assertThat(reputacion.maximoSiguiente(proveedor)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM alerta WHERE tipo = 'reputacion_critica' AND proveedor_id = ?",
                Integer.class, proveedor)).isEqualTo(1);
        assertThat(asignar(proveedor, 1, M).regla()).isEqualTo("P3");
        assertThat(reputacion.mensaje(proveedor)).contains("hasta que el supervisor lo rehabilite");

        assertThatThrownBy(() -> reputacion.rehabilitar("999000001", "Revisé las entregas", "ordenador"))
                .isInstanceOf(ResponseStatusException.class);
        Informe informe = reputacion.rehabilitar("999000001", "Revisé las entregas con la alcaldía", "supervisor");
        assertThat(informe.puntaje()).isEqualTo(50);
        assertThat(informe.maximo()).as("la mitad del contrato más grande").isEqualTo(5 * M);
        assertThat(asignar(proveedor, 5, M).regla()).isNull();
    }

    @Test
    void laDemoBajaElCupoEnVivoYNoDejaRastro() {
        long eventos = jdbc.queryForObject("SELECT count(*) FROM reputacion_evento", Long.class);
        VozDeLaComunidad.Resultado r = demo.correr();
        assertThat(r.puntajeAntes()).isEqualTo(100);
        assertThat(r.puntajeDespues()).isEqualTo(67);
        assertThat(r.maximoAntes()).isNull();
        assertThat(r.maximoDespues()).isEqualTo(17_232_600L);
        assertThat(r.bloqueado()).as("pasos: %s", r.pasos()).isTrue();
        assertThat(r.regla()).isEqualTo("P3");
        assertThat(r.mensaje()).contains("bajó de $ 22.000.000 a $ 17.232.600");
        assertThat(r.cabe()).isTrue();
        assertThat(r.bloque()).isNotNull();
        assertThat(r.cadenaIntegra()).isTrue();
        assertThat(r.informe().curva().getLast().puntaje()).isEqualTo(67);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM reputacion_evento", Long.class)).isEqualTo(eventos);
    }

    private long recibida(int n) {
        long contrato = asignar(proveedor, 10, M).id();
        long id = facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-" + n, "%096x".formatted(n),
                DIA.plusMonths(n), 10, M, null, null), ROL).id();
        facturas.recibir(id, new SolicitudRecibido("Acueducto municipal", DIA, 10, "Remisión " + n), "supervisor");
        return id;
    }

    private long enVivo(long factura) {
        return jdbc.queryForObject("SELECT id FROM llamada WHERE factura_id = ? AND NOT simulada", Long.class, factura);
    }
}
