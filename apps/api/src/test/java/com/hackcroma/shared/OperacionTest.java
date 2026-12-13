package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.blockchain.application.LedgerService;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

/** Por HTTP de verdad: aquí importan los filtros y lo que recibe el cliente. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class OperacionTest extends BaseDePrueba {

    @Value("${local.server.port}")
    int puerto;

    @Value("${app.limites.ia-por-minuto}")
    int ia;

    @Autowired
    TransactionTemplate transaccion;

    @Autowired
    LedgerService ledger;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void sinLlaves() {
        jdbc.update("DELETE FROM idempotencia");
    }

    // ── Idempotencia ──

    @Test
    void repetirLaMismaLlaveNoCreaOtroContrato() throws Exception {
        String llave = UUID.randomUUID().toString();
        HttpResponse<String> primera = post("/asignaciones", contrato(5), "Idempotency-Key", llave);
        HttpResponse<String> segunda = post("/asignaciones", contrato(5), "Idempotency-Key", llave);
        assertThat(primera.statusCode()).isEqualTo(201);
        assertThat(segunda.statusCode()).isEqualTo(201);
        assertThat(segunda.body()).isEqualTo(primera.body());
        assertThat(segunda.headers().firstValue("Idempotent-Replayed")).contains("true");
        assertThat(contratos()).isEqualTo(1);
    }

    @Test
    void veinteReintentosSimultaneosCreanUnSoloContrato() {
        String llave = UUID.randomUUID().toString();
        List<CompletableFuture<HttpResponse<String>>> envios = IntStream.range(0, 20).mapToObj(i ->
                http.sendAsync(peticion("/asignaciones", contrato(5), "Idempotency-Key", llave), HttpResponse.BodyHandlers.ofString())).toList();
        assertThat(envios).extracting(e -> e.join().statusCode()).allMatch(s -> s == 201 || s == 409).contains(201);
        assertThat(contratos()).isEqualTo(1);
    }

    @Test
    void laMismaLlaveConOtrosDatosSeRechaza() throws Exception {
        post("/asignaciones", contrato(5), "Idempotency-Key", "llave-de-prueba-1");
        HttpResponse<String> otra = post("/asignaciones", contrato(6), "Idempotency-Key", "llave-de-prueba-1");
        assertThat(otra.statusCode()).isEqualTo(422);
        assertThat(otra.body()).contains("llave_reutilizada");
        assertThat(contratos()).isEqualTo(1);
    }

    @Test
    void sinLlaveTodoSigueIgual() throws Exception {
        post("/asignaciones", contrato(5));
        post("/asignaciones", contrato(5));
        assertThat(contratos()).isEqualTo(2);
    }

    // ── Errores ──

    @Test
    void cadaErrorTraeSuCodigo() throws Exception {
        assertThat(post("/asignaciones", contrato(400)).body()).contains("\"codigo\":\"tope_excedido\"", "\"regla\":\"C1\"", "\"details\":{");
        assertThat(post("/asignaciones", "{").body()).contains("\"codigo\":\"datos_invalidos\"");
        assertThat(post("/compromisos/abc/retirar", "{}").statusCode()).isEqualTo(400);
        HttpResponse<String> ruta = get("/no-existe");
        assertThat(ruta.statusCode()).isEqualTo(404);
        assertThat(ruta.body()).contains("\"codigo\":\"no_encontrado\"").doesNotContain("trace");
        assertThat(post("/cuadre", "{}").statusCode()).isEqualTo(405);
        assertThat(get("/v3/api-docs").body()).contains("tope_excedido", "demasiadas_peticiones");
    }

    @Test
    void unCuerpoEnormeSeRechazaYElNavegadorPuedeLeerElError() throws Exception {
        HttpResponse<String> r = post("/facturas", "x".repeat(1_100_000), "Origin", "http://localhost:4200");
        assertThat(r.statusCode()).isEqualTo(413);
        assertThat(r.body()).contains("peticion_muy_grande");
        assertThat(r.headers().firstValue("Access-Control-Allow-Origin")).contains("http://localhost:4200");
    }

    // ── Límites ──

    /** Caddy solo escribe `X-Forwarded-For`: lo demás lo puede mandar cualquiera para parecer otra IP u otra ruta. */
    @Test
    void elClienteNoSaltaElLimiteConSusEncabezados() {
        // El contador vuelve a cero cada minuto: con el doble más uno, algún minuto pasa del límite aunque cambie a mitad.
        assertThat(IntStream.rangeClosed(0, 2 * ia).map(i -> post("/ai/chat", "{}", "Forwarded", "for=203.0.113." + i).statusCode()))
                .contains(429);
        assertThat(IntStream.rangeClosed(0, 2 * ia).map(i -> post("/ai/chat", "{}", "X-Forwarded-Prefix", "/otra").statusCode()))
                .contains(429);
    }

    // ── Salud ──

    @Test
    void laSaludSeparaCadaServicioYNoSeCaeSiFaltaUnoOpcional() throws Exception {
        HttpResponse<String> r = get("/health");
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).contains("\"postgres\":{", "\"analisis\":{", "\"ia\":{", "\"ms\":");
        assertThat(get("/health/readiness").statusCode()).isEqualTo(200);
    }

    // ── Fallas de la base ──

    @Test
    void siSeCortaLaBaseAMitadNoQuedaNada() {
        long bloques = ledger.chain().size();
        try {
            transaccion.executeWithoutResult(t -> {
                asignar(proveedor, 5, M);
                jdbc.queryForList("SELECT pg_terminate_backend(pg_backend_pid())");
            });
        } catch (RuntimeException esperada) {
            // La conexión se cortó con el contrato ya escrito y sellado, pero sin confirmar.
        }
        assertThat(contratos()).isZero();
        assertThat(ledger.chain()).hasSize((int) bloques);
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void siLaBaseSeQuedaEsperandoRespondeYNoGuardaNada() {
        HttpResponse<String> r = transaccion.execute(t -> {
            jdbc.queryForList("SELECT id FROM emergencia WHERE id = 1 FOR UPDATE");
            return post("/asignaciones", contrato(5));
        });
        assertThat(r.statusCode()).isEqualTo(503);
        assertThat(r.body()).contains("base_no_disponible");
        assertThat(contratos()).isZero();
    }

    private int contratos() {
        return jdbc.queryForObject("SELECT count(*) FROM asignacion WHERE estado <> 'bloqueada'", Integer.class);
    }

    private String contrato(long cantidad) {
        return """
                {"actorId":%d,"rubroId":%d,"proveedorId":%d,"municipio":"Pereira","item":"Agua","unidad":"unidad",
                 "cantidad":%d,"precioUnitario":1000000,"acto":"Resolución 1"}""".formatted(estado, agua, proveedor, cantidad);
    }

    private HttpResponse<String> get(String ruta) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String ruta, String cuerpo, String... encabezados) {
        return http.sendAsync(peticion(ruta, cuerpo, encabezados), HttpResponse.BodyHandlers.ofString()).join();
    }

    private HttpRequest peticion(String ruta, String cuerpo, String... encabezados) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + puerto + ruta))
                .header("Content-Type", "application/json").header("X-Rol", "ordenador")
                .POST(HttpRequest.BodyPublishers.ofString(cuerpo));
        if (encabezados.length > 0) {
            b.headers(encabezados);
        }
        return b.build();
    }
}
