package com.hackcroma.demo.application;

import com.hackcroma.demo.DemoModule;
import com.hackcroma.demo.domain.GeneradorIntentos;
import com.hackcroma.demo.domain.Intento;
import com.hackcroma.demo.domain.Intento.Clase;
import com.hackcroma.demo.domain.Intento.Desenlace;
import com.hackcroma.shared.Movimientos;
import jakarta.annotation.PreDestroy;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Las corridas del agente atacante: genera los intentos con una semilla, los corre con {@link AgenteAtacante} y, después
 * de que cada simulacro se revierte, guarda en la base real el resumen y los intentos que pasaron (en una transacción
 * normal, fuera del simulacro). Una corrida a la vez; corre en un hilo aparte y la web la sigue por consulta periódica.
 */
@Service
@DemoModule
public class RedTeamService {

    /** Más que esto no cabe en una noche razonable ni en la memoria de la ráfaga en vivo. */
    public static final int MAXIMO = 2000;

    private static final Logger LOG = LoggerFactory.getLogger(RedTeamService.class);
    private static final SecureRandom AZAR = new SecureRandom();
    /** Corridas cuyos intentos se guardan en memoria para la ráfaga en vivo (no van a la base: solo los que pasan). */
    private static final int EN_MEMORIA = 5;

    private final AgenteAtacante agente;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final ExecutorService hilo = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "agente-atacante");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean ocupado = new AtomicBoolean();
    private final Map<Long, List<Desenlace>> vivos = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, List<Desenlace>> mayor) {
            return size() > EN_MEMORIA;
        }
    });

    public RedTeamService(AgenteAtacante agente, JdbcTemplate jdbc, ObjectMapper json, PlatformTransactionManager transacciones) {
        this.agente = agente;
        this.jdbc = jdbc;
        this.json = json;
        this.tx = new TransactionTemplate(transacciones);
    }

    /** Una corrida que quedó «corriendo» es de antes de reiniciar la API: ya no va a terminar. */
    @jakarta.annotation.PostConstruct
    void limpiarHuerfanas() {
        jdbc.update("""
                UPDATE redteam_corrida SET estado = 'fallida', error = 'la API se reinició durante la corrida', terminada_en = now()
                WHERE estado = 'corriendo'""");
    }

    @PreDestroy
    void apagar() {
        hilo.shutdownNow();
    }

    // ─── lanzar ──────────────────────────────────────────────────────────────

    /** Arranca en segundo plano y devuelve la corrida recién creada. 409 si ya hay una corriendo. */
    public Corrida lanzar(int n, Long semilla, String origen, String rol) {
        long id = reservar(n, semilla, origen, rol);
        Corrida corrida = corrida(id);
        try {
            hilo.submit(() -> ejecutar(id, corrida.semilla(), n));
        } catch (RuntimeException e) {
            ocupado.set(false);
            throw e;
        }
        return corrida;
    }

    /** La misma corrida, en este hilo: para el programador nocturno y las pruebas. */
    public Corrida correr(int n, Long semilla, String origen, String rol) {
        long id = reservar(n, semilla, origen, rol);
        ejecutar(id, corrida(id).semilla(), n);
        return corrida(id);
    }

    private long reservar(int n, Long semilla, String origen, String rol) {
        if (n < 1 || n > MAXIMO) {
            throw new IllegalArgumentException("n va de 1 a %d intentos".formatted(MAXIMO));
        }
        if (!ocupado.compareAndSet(false, true)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "ya hay una corrida del agente atacante en curso");
        }
        try {
            long s = semilla != null ? semilla : AZAR.nextLong() & 0x1F_FFFF_FFFF_FFFFL;   // cabe en un número de JavaScript
            return jdbc.queryForObject("INSERT INTO redteam_corrida (semilla, n, origen, rol) VALUES (?, ?, ?, ?) RETURNING id",
                    Long.class, s, n, origen, rol);
        } catch (RuntimeException e) {
            ocupado.set(false);
            throw e;
        }
    }

    private void ejecutar(long id, long semilla, int n) {
        long inicio = System.nanoTime();
        List<Desenlace> lista = Collections.synchronizedList(new ArrayList<>());
        vivos.put(id, lista);
        Marcador m = new Marcador();
        try {
            List<Intento> intentos = GeneradorIntentos.generar(semilla, n);
            agente.correr(intentos, tanda -> {
                // El simulacro de la tanda ya se revirtió: esto va a la base real.
                lista.addAll(tanda);
                m.sumar(tanda);
                guardar(id, tanda, m, (System.nanoTime() - inicio) / 1_000_000, null);
            });
            guardar(id, List.of(), m, (System.nanoTime() - inicio) / 1_000_000, "terminada");
            LOG.info("agente atacante: corrida {} (semilla {}): {} intentos, {} frenados, {} retenidos, {} pasaron, {} errores, {} ms",
                    id, semilla, m.procesados, m.frenados, m.retenidos, m.pasaron, m.errores, (System.nanoTime() - inicio) / 1_000_000);
        } catch (RuntimeException e) {
            LOG.error("agente atacante: la corrida {} falló", id, e);
            jdbc.update("UPDATE redteam_corrida SET estado = 'fallida', error = ?, terminada_en = now(), milisegundos = ? WHERE id = ?",
                    String.valueOf(e.getMessage()), (System.nanoTime() - inicio) / 1_000_000, id);
        } finally {
            ocupado.set(false);
        }
    }

    /** Lo que se va contando de la corrida. */
    private static final class Marcador {
        int procesados;
        int frenados;
        int retenidos;
        int pasaron;
        int errores;
        long enJuego;
        long pasaronPesos;
        final Map<String, Integer> porRegla = new TreeMap<>();
        final Map<String, Map<String, Integer>> porTipo = new TreeMap<>();

        void sumar(List<Desenlace> tanda) {
            for (Desenlace d : tanda) {
                procesados++;
                enJuego += d.pesos();
                String columna = switch (d.clase()) {
                    case FRENADO -> {
                        frenados++;
                        yield "frenados";
                    }
                    case RETENIDO -> {
                        retenidos++;
                        yield "retenidos";
                    }
                    case PASO -> {
                        pasaron++;
                        pasaronPesos += d.pesos();
                        yield "pasaron";
                    }
                    case ERROR -> {
                        errores++;
                        yield "errores";
                    }
                };
                if (d.clase() != Clase.PASO) {
                    porRegla.merge(d.regla(), 1, Integer::sum);
                }
                porTipo.computeIfAbsent(d.tipo(), t -> new TreeMap<>()).merge(columna, 1, Integer::sum);
            }
        }
    }

    private void guardar(long id, List<Desenlace> tanda, Marcador m, long ms, String estado) {
        tx.executeWithoutResult(s -> {
            jdbc.update("""
                    UPDATE redteam_corrida SET procesados = ?, frenados = ?, retenidos = ?, pasaron = ?, errores = ?,
                           por_regla = ?::jsonb, por_tipo = ?::jsonb, pesos_en_juego = ?, pesos_que_pasaron = ?, milisegundos = ?,
                           estado = COALESCE(?::text, estado), terminada_en = CASE WHEN ?::text IS NULL THEN NULL ELSE now() END
                    WHERE id = ?""", m.procesados, m.frenados, m.retenidos, m.pasaron, m.errores,
                    json.writeValueAsString(m.porRegla), json.writeValueAsString(m.porTipo), m.enJuego, m.pasaronPesos, ms,
                    estado, estado, id);
            for (Desenlace d : tanda) {
                if (d.clase() == Clase.PASO) {
                    Map<String, Object> parametros = new LinkedHashMap<>(d.parametros());
                    parametros.put("traza", d.traza());
                    jdbc.update("""
                            INSERT INTO redteam_propuesta (corrida_id, numero, tipo, variante, descripcion, parametros, pesos,
                                                           regla_propuesta)
                            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?)""", id, d.numero(), d.tipo(), d.variante(), d.descripcion(),
                            json.writeValueAsString(parametros), d.pesos(), d.reglaPropuesta());
                }
            }
        });
    }

    // ─── leer ────────────────────────────────────────────────────────────────

    public record Corrida(long id, long semilla, int n, String origen, String rol, String estado, int procesados, int frenados,
                          int retenidos, int pasaron, int errores, Map<String, Integer> porRegla,
                          Map<String, Map<String, Integer>> porTipo, long pesosEnJuego, long pesosQuePasaron, long milisegundos,
                          String error, Instant iniciadaEn, Instant terminadaEn) {
    }

    /** Un intento tal como lo ve la ráfaga en vivo: sin la traza ni los parámetros. */
    public record Fila(int numero, String tipo, String variante, String descripcion, Clase clase, String regla, String detalle,
                       long pesos) {
    }

    /** La corrida y sus intentos desde `desde` (para la consulta periódica). `intentos` vacío si ya no está en memoria. */
    public record Vivo(Corrida corrida, List<Fila> intentos, boolean enMemoria) {
    }

    public record Propuesta(long id, long corridaId, long semilla, int numero, String tipo, String variante, String descripcion,
                            Map<String, Object> parametros, long pesos, String reglaPropuesta, String estado, String revisor,
                            String motivo, Instant creadaEn, Instant resueltaEn) {
    }

    /** Las últimas corridas, la que está en curso (si hay) y cuántas propuestas esperan revisión. */
    public record Tablero(List<Corrida> corridas, Corrida ultima, Long enCurso, int pendientes) {
    }

    public Tablero tablero() {
        List<Corrida> corridas = jdbc.query("SELECT * FROM redteam_corrida ORDER BY id DESC LIMIT 10", this::mapear);
        Corrida ultima = corridas.stream().filter(c -> "terminada".equals(c.estado())).findFirst().orElse(null);
        Long enCurso = corridas.stream().filter(c -> "corriendo".equals(c.estado())).map(Corrida::id).findFirst().orElse(null);
        int pendientes = jdbc.queryForObject("SELECT count(*)::int FROM redteam_propuesta WHERE estado = 'pendiente'", Integer.class);
        return new Tablero(corridas, ultima, enCurso, pendientes);
    }

    public Corrida corrida(long id) {
        return jdbc.query("SELECT * FROM redteam_corrida WHERE id = ?", this::mapear, id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no existe la corrida " + id));
    }

    public Vivo vivo(long id, int desde) {
        Corrida c = corrida(id);
        List<Desenlace> lista = vivos.get(id);
        if (lista == null) {
            return new Vivo(c, List.of(), false);
        }
        List<Fila> filas;
        synchronized (lista) {
            filas = lista.stream().skip(Math.max(0, desde)).map(d -> new Fila(d.numero(), d.tipo(), d.variante(), d.descripcion(),
                    d.clase(), d.regla(), d.detalle(), d.pesos())).toList();
        }
        return new Vivo(c, filas, true);
    }

    public List<Propuesta> propuestas(String estado) {
        if (estado != null && !List.of("pendiente", "aceptada", "descartada").contains(estado)) {
            throw new IllegalArgumentException("el estado es pendiente, aceptada o descartada");
        }
        return jdbc.query("""
                SELECT p.*, c.semilla FROM redteam_propuesta p JOIN redteam_corrida c ON c.id = p.corrida_id
                WHERE ?::text IS NULL OR p.estado = ? ORDER BY p.id DESC LIMIT 200""", (rs, i) -> new Propuesta(rs.getLong("id"),
                rs.getLong("corrida_id"), rs.getLong("semilla"), rs.getInt("numero"), rs.getString("tipo"), rs.getString("variante"),
                rs.getString("descripcion"), json.readValue(rs.getString("parametros"), new TypeReference<Map<String, Object>>() { }),
                rs.getLong("pesos"), rs.getString("regla_propuesta"), rs.getString("estado"), rs.getString("revisor"),
                rs.getString("motivo"), instante(rs.getObject("creada_en", OffsetDateTime.class)),
                instante(rs.getObject("resuelta_en", OffsetDateTime.class))), estado, estado);
    }

    /** Solo el supervisor decide si la regla propuesta se acepta (para construirla) o se descarta. */
    public Propuesta resolver(long id, boolean aceptar, String motivo, String rol) {
        if (!"supervisor".equals(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "solo el supervisor resuelve las propuestas del agente atacante");
        }
        String razon = motivo == null || motivo.isBlank() ? null : Movimientos.texto(motivo, "el motivo");
        int filas = jdbc.update("""
                UPDATE redteam_propuesta SET estado = ?, revisor = ?, motivo = ?, resuelta_en = now()
                WHERE id = ? AND estado = 'pendiente'""", aceptar ? "aceptada" : "descartada", rol, razon, id);
        if (filas == 0) {
            throw new IllegalArgumentException("no hay una propuesta pendiente con ese id");
        }
        return propuestas(null).stream().filter(p -> p.id() == id).findFirst().orElseThrow();
    }

    private Corrida mapear(java.sql.ResultSet rs, int fila) throws java.sql.SQLException {
        return new Corrida(rs.getLong("id"), rs.getLong("semilla"), rs.getInt("n"), rs.getString("origen"), rs.getString("rol"),
                rs.getString("estado"), rs.getInt("procesados"), rs.getInt("frenados"), rs.getInt("retenidos"), rs.getInt("pasaron"),
                rs.getInt("errores"), json.readValue(rs.getString("por_regla"), new TypeReference<Map<String, Integer>>() { }),
                json.readValue(rs.getString("por_tipo"), new TypeReference<Map<String, Map<String, Integer>>>() { }),
                rs.getLong("pesos_en_juego"), rs.getLong("pesos_que_pasaron"), rs.getLong("milisegundos"), rs.getString("error"),
                instante(rs.getObject("iniciada_en", OffsetDateTime.class)), instante(rs.getObject("terminada_en", OffsetDateTime.class)));
    }

    private static Instant instante(OffsetDateTime fecha) {
        return fecha == null ? null : fecha.toInstant();
    }
}
