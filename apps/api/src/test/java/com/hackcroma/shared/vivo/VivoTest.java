package com.hackcroma.shared.vivo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.demo.application.Simulacro;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * `/vivo` de punta a punta, con un servidor de verdad y un cliente WebSocket: avisa solo lo que se confirmó, junta las
 * ráfagas y rechaza el handshake de un origen que no está en CORS.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.vivo.espera-ms=100", "app.vivo.intervalo-ms=400", "app.vivo.por-ip=3"})
class VivoTest extends BaseDePrueba {

    @LocalServerPort
    int puerto;

    @Autowired
    PlatformTransactionManager transacciones;

    @Autowired
    Simulacro simulacro;

    private final List<WebSocket> abiertos = new CopyOnWriteArrayList<>();

    @AfterEach
    void cerrar() {
        abiertos.forEach(WebSocket::abort);
    }

    @Test
    void avisaDespuesDelCommitYJuntaLaRafaga() throws Exception {
        Oyente oyente = conectar("http://localhost:4200");
        // Solo cuentan los avisos de la ráfaga: lo que selló el escenario de BaseDePrueba puede llegar tarde
        // en una máquina lenta (pasó en el CI), así que se filtra por número de bloque y no por tiempo.
        long antes = jdbc.queryForObject("SELECT coalesce(max(id), 0) FROM ledger_entries", Long.class);

        long inicio = System.nanoTime();
        for (int i = 0; i < 20; i++) {
            cupo.crearRubro("Ráfaga " + i, 1, "", ROL);
        }
        long intervalos = (System.nanoTime() - inicio) / 400_000_000L;
        Thread.sleep(1500);

        List<String> cambios = oyente.cambios().stream().filter(m -> bloque(m) > antes).toList();
        // Uno o dos avisos por la ráfaga, y a lo sumo uno más por cada intervalo de 400 ms que haya tardado.
        assertThat(cambios).isNotEmpty().hasSizeLessThanOrEqualTo((int) Math.min(19, 2 + intervalos))
                .allSatisfy(m -> assertThat(m).contains("\"area\":\"cupo\"").doesNotContain("Ráfaga"));
        // El aviso que juntó varios registros va sin id. El otro, si lo hay, pudo llevar uno solo y sí lo trae.
        assertThat(cambios).anySatisfy(m -> assertThat(m).doesNotContain("\"id\""));
    }

    @Test
    void loQueSeRevierteNoAvisa() throws Exception {
        Oyente oyente = conectar(null);
        Thread.sleep(600);
        oyente.recibidos.clear();

        TransactionTemplate tx = new TransactionTemplate(transacciones);
        tx.executeWithoutResult(estado -> {
            cupo.crearActor("Se revierte", "publico", ROL);
            estado.setRollbackOnly();
        });
        simulacro.correr(esquema -> cupo.crearActor("Actor del simulacro", "publico", ROL));
        Thread.sleep(700);
        assertThat(oyente.cambios()).isEmpty();

        proveedores.inscribir(solicitud("999000077", "Calle 77"), "ordenador");
        Thread.sleep(700);
        assertThat(oyente.cambios()).anySatisfy(m -> assertThat(m).contains("\"area\":\"proveedores\""));
    }

    @Test
    void rechazaOtroOrigenYElExcesoPorIp() throws Exception {
        Thread.sleep(300);   // las conexiones de otras pruebas ya se descontaron
        assertThatThrownBy(() -> conectar("https://otro-sitio.example"))
                .isInstanceOf(ExecutionException.class);
        conectar("http://localhost:4200");
        conectar("http://localhost:4200");
        conectar("http://localhost:4200");
        assertThatThrownBy(() -> conectar("http://localhost:4200")).isInstanceOf(ExecutionException.class);
    }

    private Oyente conectar(String origen) throws Exception {
        Oyente oyente = new Oyente();
        WebSocket.Builder b = HttpClient.newHttpClient().newWebSocketBuilder().connectTimeout(Duration.ofSeconds(5));
        if (origen != null) {
            b.header("Origin", origen);
        }
        abiertos.add(b.buildAsync(URI.create("ws://localhost:" + puerto + "/vivo"), oyente).get());
        return oyente;
    }

    static final class Oyente implements WebSocket.Listener {
        final List<String> recibidos = new CopyOnWriteArrayList<>();

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence texto, boolean ultimo) {
            recibidos.add(texto.toString());
            ws.request(1);
            return null;
        }

        List<String> cambios() {
            return recibidos.stream().filter(m -> m.contains("\"cambio\"")).toList();
        }
    }

    private static long bloque(String mensaje) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"bloque\":(\\d+)").matcher(mensaje);
        return m.find() ? Long.parseLong(m.group(1)) : -1;
    }
}
