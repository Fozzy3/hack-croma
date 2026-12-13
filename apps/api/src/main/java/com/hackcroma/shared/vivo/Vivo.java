package com.hackcroma.shared.vivo;

import com.hackcroma.blockchain.domain.BloqueSellado;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * `/vivo`: avisa a los navegadores qué área cambió, para que vuelvan a pedir solo lo que muestran. Nunca manda datos
 * del negocio: `{"tipo":"cambio","area":"cupo","id":12,"bloque":345}` y, cada 25 s, `{"tipo":"ping"}`.
 *
 * El aviso sale del sello de la cadena (LedgerService publica BloqueSellado) y solo DESPUÉS del commit: lo que se
 * revierte, como las corridas del simulacro, no avisa nada. Las ráfagas se juntan: por área, el primer cambio espera
 * `espera` ms a que lleguen los demás y entre dos avisos de la misma área pasa al menos `intervalo` ms. Como el aviso
 * es el mismo para todas las conexiones, cada una recibe a lo sumo uno por área y por intervalo, aunque una carga
 * grande selle cientos de bloques. Si en la ráfaga hubo varios registros, el aviso va sin `id`.
 *
 * Cada modo (real y demo) tiene su propia API detrás de Caddy, así que cada uno oye solo sus cambios.
 *
 * ponytail: en memoria, para una sola copia de la API. Con varias, repartir el aviso por LISTEN/NOTIFY de Postgres.
 */
@Component
public class Vivo extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(Vivo.class);
    static final String IP = "vivo.ip";
    private static final TextMessage PING = new TextMessage("{\"tipo\":\"ping\"}");

    private final long espera;
    private final long intervalo;
    private final int porIp;
    private final Clock reloj;
    private final ScheduledExecutorService programador = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread hilo = new Thread(r, "vivo");
        hilo.setDaemon(true);
        return hilo;
    });

    private final Set<WebSocketSession> sesiones = ConcurrentHashMap.newKeySet();
    private final Map<String, Integer> abiertasPorIp = new HashMap<>();
    /** Lo que espera salir, por área. Lo cuida el candado de this. */
    private final Map<String, Pendiente> pendientes = new HashMap<>();
    private final Map<String, Long> ultimoAviso = new HashMap<>();

    public Vivo(@Value("${app.vivo.espera-ms:300}") long espera, @Value("${app.vivo.intervalo-ms:1000}") long intervalo,
                @Value("${app.vivo.latido-s:25}") long latido, @Value("${app.vivo.por-ip:8}") int porIp) {
        this.espera = espera;
        this.intervalo = intervalo;
        this.porIp = porIp;
        this.reloj = Clock.systemUTC();
        programador.scheduleAtFixedRate(this::latir, latido, latido, TimeUnit.SECONDS);
    }

    @PreDestroy
    void cerrar() {
        programador.shutdownNow();
    }

    /** Solo después del commit. Sin transacción no hay bloque, así que no hace falta fallbackExecution. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alSellar(BloqueSellado bloque) {
        avisar(Areas.de(bloque.contenido()), Areas.id(bloque.contenido()), bloque.bloque());
    }

    synchronized void avisar(String area, Long id, long bloque) {
        Pendiente p = pendientes.get(area);
        if (p != null) {
            p.sumar(id, bloque);
            return;
        }
        pendientes.put(area, new Pendiente(id, bloque));
        long desdeElUltimo = reloj.millis() - ultimoAviso.getOrDefault(area, Long.MIN_VALUE / 2);
        long demora = Math.max(espera, intervalo - desdeElUltimo);
        programador.schedule(() -> soltar(area), demora, TimeUnit.MILLISECONDS);
    }

    private void soltar(String area) {
        Pendiente p;
        synchronized (this) {
            p = pendientes.remove(area);
            ultimoAviso.put(area, reloj.millis());
        }
        if (p != null) {
            difundir(new TextMessage(p.json(area)));
        }
    }

    private void latir() {
        difundir(PING);
    }

    private void difundir(TextMessage mensaje) {
        for (WebSocketSession s : sesiones) {
            if (!s.isOpen()) {
                sesiones.remove(s);
                continue;
            }
            try {
                s.sendMessage(mensaje);
            } catch (IOException | RuntimeException e) {
                // Una conexión caída no frena a las demás; el navegador se reconecta solo.
                sesiones.remove(s);
                log.debug("vivo: no se pudo avisar a {}: {}", s.getId(), e.getMessage());
            }
        }
    }

    /** ¿Puede esta IP abrir otra conexión? Lo pregunta el handshake antes de aceptar. */
    synchronized boolean hayCupo(String ip) {
        return abiertasPorIp.getOrDefault(ip, 0) < porIp;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession sesion) throws IOException {
        String ip = String.valueOf(sesion.getAttributes().get(IP));
        synchronized (this) {
            int abiertas = abiertasPorIp.getOrDefault(ip, 0);
            if (abiertas >= porIp) {
                sesion.close(CloseStatus.POLICY_VIOLATION.withReason("demasiadas conexiones desde esta IP"));
                return;
            }
            abiertasPorIp.put(ip, abiertas + 1);
        }
        sesion.getAttributes().put("vivo.contada", true);
        // 5 s para escribir y 64 KB en cola: un navegador lento no traba el hilo de los avisos.
        sesiones.add(new ConcurrentWebSocketSessionDecorator(sesion, 5_000, 64 * 1024,
                ConcurrentWebSocketSessionDecorator.OverflowStrategy.DROP));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession sesion, CloseStatus estado) {
        sesiones.removeIf(s -> s.getId().equals(sesion.getId()));
        if (sesion.getAttributes().remove("vivo.contada") != null) {
            String ip = String.valueOf(sesion.getAttributes().get(IP));
            synchronized (this) {
                abiertasPorIp.computeIfPresent(ip, (k, n) -> n > 1 ? n - 1 : null);
            }
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession sesion, TextMessage mensaje) {
        // Solo habla el servidor: lo que mande el navegador se ignora.
    }

    int conexiones() {
        return sesiones.size();
    }

    /** Lo que se juntó de un área mientras esperaba salir. */
    private static final class Pendiente {
        private Long id;
        private boolean varios;
        private long bloque;

        Pendiente(Long id, long bloque) {
            this.id = id;
            this.bloque = bloque;
        }

        void sumar(Long otro, long bloque) {
            varios |= !java.util.Objects.equals(id, otro);
            this.bloque = Math.max(this.bloque, bloque);
        }

        String json(String area) {
            String conId = varios || id == null ? "" : ",\"id\":" + id;
            return "{\"tipo\":\"cambio\",\"area\":\"%s\"%s,\"bloque\":%d}".formatted(area, conId, bloque);
        }
    }
}
