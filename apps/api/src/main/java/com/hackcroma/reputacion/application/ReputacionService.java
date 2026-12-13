package com.hackcroma.reputacion.application;

import static com.hackcroma.shared.Movimientos.pesos;

import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.reputacion.domain.Reputacion;
import com.hackcroma.shared.Movimientos;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * La voz de la comunidad mueve el cupo. Lo que contestan las familias en las llamadas (y, con menos
 * peso, lo que reportan los vecinos en la veeduría) baja o recupera la reputación del proveedor, y esa reputación
 * recorta lo máximo que puede recibir en su próximo contrato (regla P3, ver {@link Reputacion}).
 *
 * Todo es evento: la curva se reconstruye desde `reputacion_evento` y cada cambio de puntaje queda sellado en la
 * cadena. Quien llama ya tiene el candado de la emergencia ({@link Movimientos#bloquear()}).
 *
 * <b>Base del máximo</b>: si el proveedor tiene monto máximo propio, lo que le queda de él; si no, el contrato más
 * grande que ya le aceptaron (la escala que demostró). Con reputación de 80 o más no hay recorte.
 */
@Service
public class ReputacionService {

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final LedgerService ledger;

    public ReputacionService(JdbcTemplate jdbc, Movimientos movimientos, LedgerService ledger) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.ledger = ledger;
    }

    /** `maximo` null: la reputación no le recorta nada. `base` null: no hay con qué medir (sin contratos ni máximo). */
    public record Limite(int puntaje, int factorPb, Long base, Long maximo) {
        public boolean recortado() {
            return maximo != null;
        }
    }

    public record Punto(Instant fecha, int puntaje) {
    }

    public record Evento(long id, String origen, String tipo, int delta, int puntaje, String detalle, Instant creadoEn) {
    }

    public record Informe(long proveedorId, String nit, String razonSocial, int puntaje, int factorPb, boolean critica,
                         Long base, Long maximo, String mensaje, Map<String, Integer> reportes, List<Punto> curva,
                         List<Evento> eventos) {
    }

    // ─── lo que mueve la reputación ───────────────────────────────────────────

    /** Al contestar una llamada de la ronda. Idempotente: la misma llamada cuenta una sola vez. */
    public void alResponder(long llamadaId, String rol) {
        Map<String, Object> l = jdbc.queryForList("""
                SELECT l.veredicto, l.respuesta, l.cantidad_esperada, l.cantidad_reportada, l.familia, l.factura_id,
                       a.proveedor_id, a.item
                FROM llamada l JOIN factura f ON f.id = l.factura_id JOIN asignacion a ON a.id = f.asignacion_id
                WHERE l.id = ?""", llamadaId).stream().findFirst().orElse(null);
        if (l == null || l.get("proveedor_id") == null) {
            return;
        }
        String veredicto = Reputacion.veredicto((String) l.get("veredicto"), (String) l.get("respuesta"));
        if (veredicto == null) {
            return;
        }
        int delta = Reputacion.porLlamada(veredicto, (Long) l.get("cantidad_esperada"), (Long) l.get("cantidad_reportada"));
        String detalle = "La familia %s, sobre «%s» (factura #%s): %s".formatted(
                l.get("familia") == null ? "#" + llamadaId : l.get("familia"), l.get("item"), l.get("factura_id"),
                veredicto.replace('_', ' '));
        registrar((Long) l.get("proveedor_id"), "llamada", veredicto, llamadaId, null, delta, detalle, rol);
    }

    /**
     * Un reporte ciudadano en un municipio: baja un poco a cada proveedor con contratos aceptados o en revisión ahí.
     * `enElMunicipio` es la comparación de la veeduría («Pereira, Risaralda» con «Pereira»).
     */
    public void alReporteCiudadano(long reporteId, String tipo, Predicate<String> enElMunicipio) {
        int delta = Reputacion.porReporte(tipo);
        if (delta == 0) {
            return;
        }
        List<Long> proveedores = jdbc.queryForList("""
                SELECT DISTINCT proveedor_id, municipio FROM asignacion
                WHERE proveedor_id IS NOT NULL AND estado IN ('aceptada', 'revision')""").stream()
                .filter(a -> enElMunicipio.test((String) a.get("municipio")))
                .map(a -> (Long) a.get("proveedor_id")).distinct().sorted().toList();
        for (Long proveedor : proveedores) {
            registrar(proveedor, "veeduria", tipo, null, reporteId, delta,
                    "Reporte ciudadano sin verificar (%s) en un municipio donde tiene contratos".formatted(tipo.replace('_', ' ')),
                    null);
        }
    }

    /** El supervisor devuelve a 50 a un proveedor en estado crítico: vuelve a contratar, con la mitad del cupo. */
    @Transactional
    public Informe rehabilitar(String nit, String motivo, String rol) {
        if (!"supervisor".equals(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "solo el supervisor rehabilita a un proveedor");
        }
        String razon = Movimientos.texto(motivo, "el motivo");
        movimientos.bloquear();
        long id = proveedorId(nit);
        int actual = puntaje(id);
        if (!Reputacion.critica(actual)) {
            throw new IllegalArgumentException("el proveedor no está en estado crítico (reputación %d)".formatted(actual));
        }
        registrar(id, "revisor", "rehabilitacion", null, null, Reputacion.CRITICA - actual,
                "Rehabilitado por el supervisor: " + razon, rol);
        return informe(nit);
    }

    /**
     * Guarda el evento y, si el puntaje cambió, lo sella. Al caer por debajo de 50 abre una alerta sobre el
     * proveedor para el supervisor (solo si hay un rol: los reportes ciudadanos no tienen quién la firme).
     */
    private void registrar(long proveedor, String origen, String tipo, Long llamada, Long reporte, int delta,
                           String detalle, String rol) {
        if (llamada != null && Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM reputacion_evento WHERE llamada_id = ?)", Boolean.class, llamada))) {
            return;
        }
        int antes = puntaje(proveedor);
        Limite limiteAntes = limite(proveedor, antes);
        int despues = Reputacion.aplicar(antes, delta);
        long evento = jdbc.queryForObject("""
                INSERT INTO reputacion_evento (proveedor_id, origen, tipo, llamada_id, reporte_id, delta, puntaje, detalle, rol)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""", Long.class,
                proveedor, origen, tipo, llamada, reporte, despues - antes, despues, detalle, rol);
        if (despues == antes) {
            return;   // una confirmación con 100 no es un cambio: queda en la curva, no en la cadena
        }
        Limite limite = limite(proveedor, despues);
        String sello = "reputación proveedor #%d | evento #%d %s %s%s | %d -> %d | cupo máximo %s -> %s".formatted(
                proveedor, evento, origen, tipo, llamada != null ? " llamada #" + llamada : reporte != null ? " reporte #" + reporte : "",
                antes, despues, describir(limiteAntes), describir(limite));
        if (rol != null) {
            movimientos.sellar(rol, sello);
        } else {
            // Como la veeduría: sin rol, con la huella del estado.
            ledger.append(sello + " | estado " + movimientos.huella());
        }
        if (rol != null && Reputacion.critica(despues) && !Reputacion.critica(antes)) {
            movimientos.alertar("proveedor", proveedor, "reputacion_critica",
                    "La comunidad reportó problemas en sus entregas: su reputación cayó de %d a %d. No recibe contratos hasta que el supervisor lo rehabilite."
                            .formatted(antes, despues), rol);
        }
    }

    private static String describir(Limite l) {
        return !l.recortado() ? "sin recorte" : pesos(l.maximo());
    }

    // ─── lo que lee el cupo ───────────────────────────────────────────────────

    public int puntaje(long proveedor) {
        return jdbc.query("SELECT puntaje FROM reputacion_evento WHERE proveedor_id = ? ORDER BY id DESC LIMIT 1",
                (rs, n) -> rs.getInt(1), proveedor).stream().findFirst().orElse(Reputacion.INICIAL);
    }

    public Limite limite(long proveedor) {
        return limite(proveedor, puntaje(proveedor));
    }

    /** Lo único que mira CupoService: null si no hay recorte; si no, lo máximo que puede valer el próximo contrato. */
    public Long maximoSiguiente(long proveedor) {
        return limite(proveedor).maximo();
    }

    private Limite limite(long proveedor, int puntaje) {
        int factor = Reputacion.factorPb(puntaje);
        Map<String, Object> p = jdbc.queryForMap("""
                SELECT p.monto_maximo,
                       COALESCE((SELECT sum(valor) FROM asignacion WHERE proveedor_id = p.id AND estado = 'aceptada'), 0)::bigint AS asignado,
                       (SELECT max(valor) FROM asignacion WHERE proveedor_id = p.id AND estado = 'aceptada') AS mayor
                FROM proveedor p WHERE p.id = ?""", proveedor);
        Long propio = (Long) p.get("monto_maximo");
        Long base = (Long) p.get("mayor");
        if (propio != null) {
            base = Math.max(0, propio - (Long) p.get("asignado"));
        }
        if (factor == Reputacion.CIEN_POR_CIENTO) {
            return new Limite(puntaje, factor, base, null);
        }
        if (base == null) {
            // Sin contratos con qué medir: en estado crítico no contrata; si no, no hay recorte que calcular.
            return new Limite(puntaje, factor, null, Reputacion.critica(puntaje) ? 0L : null);
        }
        return new Limite(puntaje, factor, base, Reputacion.maximo(base, puntaje));
    }

    /** El texto de la regla P3, con lo que reportó la comunidad y cuánto bajó el cupo. */
    public String mensaje(long proveedor) {
        Limite l = limite(proveedor);
        Map<String, Integer> r = reportes(proveedor);
        List<String> partes = new ArrayList<>();
        agregar(partes, r.get("no_recibio"), "entrega que no llegó", "entregas que no llegaron");
        agregar(partes, r.get("entrega_incompleta"), "entrega incompleta", "entregas incompletas");
        agregar(partes, r.get("atributo_distinto"), "entrega distinta a la facturada", "entregas distintas a las facturadas");
        agregar(partes, r.get("veeduria"), "reporte ciudadano", "reportes ciudadanos");
        String que = partes.isEmpty() ? "problemas en las entregas" : unir(partes);
        String cupo = l.base() == null ? "no recibe contratos"
                : "su cupo máximo para el próximo contrato bajó de %s a %s".formatted(pesos(l.base()),
                        pesos(l.maximo() == null ? l.base() : l.maximo()));
        if (Reputacion.critica(l.puntaje())) {
            cupo += "; no recibe contratos hasta que el supervisor lo rehabilite";
        }
        return "La comunidad reportó %s de este proveedor (reputación %d/100): %s.".formatted(que, l.puntaje(), cupo);
    }

    private static void agregar(List<String> partes, Integer n, String uno, String varios) {
        if (n != null && n > 0) {
            partes.add(n + " " + (n == 1 ? uno : varios));
        }
    }

    private static String unir(List<String> partes) {
        return partes.size() == 1 ? partes.getFirst()
                : String.join(", ", partes.subList(0, partes.size() - 1)) + " y " + partes.getLast();
    }

    // ─── lo que muestra la pantalla ───────────────────────────────────────────

    public Informe informe(String nit) {
        Map<String, Object> p = jdbc.queryForList("SELECT id, nit, razon_social FROM proveedor WHERE nit = ?", nit).stream()
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no hay un proveedor con ese NIT"));
        long id = (Long) p.get("id");
        List<Evento> eventos = jdbc.query("""
                SELECT id, origen, tipo, delta, puntaje, detalle, creado_en FROM reputacion_evento
                WHERE proveedor_id = ? ORDER BY id""", (rs, n) -> new Evento(rs.getLong("id"), rs.getString("origen"),
                rs.getString("tipo"), rs.getInt("delta"), rs.getInt("puntaje"), rs.getString("detalle"),
                instante(rs.getTimestamp("creado_en"))), id);
        List<Punto> curva = new ArrayList<>();
        Instant inicio = jdbc.queryForObject("SELECT inscrito_en::timestamptz FROM proveedor WHERE id = ?", Timestamp.class, id)
                .toInstant();
        curva.add(new Punto(eventos.isEmpty() || inicio.isBefore(eventos.getFirst().creadoEn()) ? inicio
                : eventos.getFirst().creadoEn(), Reputacion.INICIAL));
        eventos.forEach(e -> curva.add(new Punto(e.creadoEn(), e.puntaje())));
        Limite l = limite(id);
        int puntaje = l.puntaje();
        return new Informe(id, (String) p.get("nit"), (String) p.get("razon_social"), puntaje, l.factorPb(),
                Reputacion.critica(puntaje), l.base(), l.maximo(), l.recortado() ? mensaje(id) : null, reportes(id), curva,
                eventos.reversed());
    }

    /** Cuántas veces dijo algo la comunidad, por tipo (solo los eventos que bajaron o subieron). */
    private Map<String, Integer> reportes(long proveedor) {
        Map<String, Integer> r = new LinkedHashMap<>();
        for (String k : List.of("no_recibio", "entrega_incompleta", "atributo_distinto", "confirmado", "veeduria")) {
            r.put(k, 0);
        }
        jdbc.query("""
                SELECT CASE WHEN origen = 'veeduria' THEN 'veeduria' ELSE tipo END AS clave, count(*)::int AS n
                FROM reputacion_evento WHERE proveedor_id = ? AND origen <> 'revisor' GROUP BY 1""",
                rs -> {
                    r.put(rs.getString("clave"), rs.getInt("n"));
                }, proveedor);
        return r;
    }

    private long proveedorId(String nit) {
        return jdbc.query("SELECT id FROM proveedor WHERE nit = ?", (rs, n) -> rs.getLong(1), nit).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no hay un proveedor con ese NIT"));
    }

    private static Instant instante(Timestamp t) {
        return t == null ? null : t.toInstant();
    }
}
