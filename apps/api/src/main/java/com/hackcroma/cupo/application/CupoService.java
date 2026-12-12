package com.hackcroma.cupo.application;

import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.Rubro;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El cupo dinámico. Toda escritura toma primero el candado de la emergencia, así
 * dos operaciones simultáneas nunca deciden sobre el mismo saldo, y sella su
 * movimiento en la cadena dentro de la misma transacción.
 *
 * ponytail: un candado para toda la emergencia; uno por rubro si algún día pesa.
 */
@Service
public class CupoService {

    /** Cien billones de pesos: holgado para la emergencia y sin riesgo de desbordar al calcular topes. */
    private static final long VALOR_MAXIMO = 100_000_000_000_000L;

    private final JdbcTemplate jdbc;
    private final LedgerService ledger;

    public CupoService(JdbcTemplate jdbc, LedgerService ledger) {
        this.jdbc = jdbc;
        this.ledger = ledger;
    }

    @Transactional
    public long crearActor(String nombre, String tipo, String rol) {
        bloquear();
        if (!List.of("publico", "privado", "ong", "cooperante").contains(tipo)) {
            throw new IllegalArgumentException("el tipo debe ser publico, privado, ong o cooperante");
        }
        long id = insertar("ya existe un actor con ese nombre",
                "INSERT INTO actor (nombre, tipo) VALUES (?, ?) RETURNING id", texto(nombre, "el nombre"), tipo);
        sellar(rol, "actor #%d registrado | tipo %s".formatted(id, tipo));
        return id;
    }

    @Transactional
    public long comprometer(long actorId, long valor, String respaldo, String rol) {
        bloquear();
        exigirExiste("actor", actorId);
        long antes = total();
        if (valor <= 0 || valor > VALOR_MAXIMO - antes) {
            throw new IllegalArgumentException("el valor debe ser mayor que cero y razonable para la emergencia");
        }
        long id = insertar(null, "INSERT INTO compromiso (actor_id, valor, respaldo) VALUES (?, ?, ?) RETURNING id",
                actorId, valor, texto(respaldo, "el documento de respaldo"));
        sellar(rol, "compromiso #%d | actor #%d | total %d -> %d".formatted(id, actorId, antes, antes + valor));
        return id;
    }

    /** Baja el total aunque algún rubro quede por encima de su tope: lo ya asignado se respeta (C5). */
    @Transactional
    public void retirar(long compromisoId, String motivo, String rol) {
        bloquear();
        long antes = total();
        String razon = texto(motivo, "el motivo");
        if (jdbc.update("UPDATE compromiso SET vigente = false WHERE id = ? AND vigente", compromisoId) == 0) {
            throw new IllegalArgumentException("no hay un compromiso vigente con ese id");
        }
        sellar(rol, "compromiso #%d retirado | total %d -> %d | motivo: %s"
                .formatted(compromisoId, antes, total(), razon));
    }

    @Transactional
    public long crearRubro(String nombre, int porcentajePb, String rol) {
        bloquear();
        if (porcentajePb < 0 || porcentajePb > Rubro.CIEN_POR_CIENTO) {
            throw new IllegalArgumentException("el porcentaje va de 0 a 10000 puntos básicos");
        }
        exigirReserva(porcentajePb);
        long id = insertar("ya existe un rubro con ese nombre",
                "INSERT INTO rubro (nombre, porcentaje_pb) VALUES (?, ?) RETURNING id",
                texto(nombre, "el nombre"), porcentajePb);
        sellar(rol, "rubro #%d creado | puntos 0 -> %d".formatted(id, porcentajePb));
        return id;
    }

    /** `origenId` o `destinoId` en null significa la reserva sin repartir. */
    @Transactional
    public void moverPuntos(Long origenId, Long destinoId, int puntosPb, String motivo, String rol) {
        bloquear();
        String razon = texto(motivo, "el motivo");
        if (puntosPb <= 0 || puntosPb > Rubro.CIEN_POR_CIENTO) {
            throw new IllegalArgumentException("los puntos a mover van de 1 a 10000");
        }
        if (java.util.Objects.equals(origenId, destinoId)) {
            throw new IllegalArgumentException("el origen y el destino deben ser distintos");
        }
        Cuadre cuadre = cuadre();
        String detalle = "";
        if (origenId == null) {
            exigirReserva(puntosPb);
        } else {
            Rubro origen = buscar(cuadre, origenId);
            int nuevo = origen.porcentajePb() - puntosPb;
            if (nuevo < 0) {
                throw new ReglaIncumplida("C3", "%s solo tiene %d puntos".formatted(origen.nombre(), origen.porcentajePb()), 0);
            }
            long faltante = origen.asignado() - Rubro.tope(cuadre.total(), nuevo);
            if (faltante > 0) {
                throw new ReglaIncumplida("C7", "%s quedaría por debajo de lo ya asignado".formatted(origen.nombre()), faltante);
            }
            detalle += cambiarPuntos(origen, nuevo);
        }
        if (destinoId != null) {
            Rubro destino = buscar(cuadre, destinoId);
            detalle += cambiarPuntos(destino, destino.porcentajePb() + puntosPb);
        }
        sellar(rol, "puntos movidos%s | motivo: %s".formatted(detalle, razon));
    }

    /** No lanza excepción si se bloquea: el intento se guarda y se sella como evidencia. */
    @Transactional
    public Asignacion asignar(SolicitudAsignacion s, String rol) {
        bloquear();
        exigirExiste("actor", s.actorId());
        Rubro rubro = buscar(cuadre(), s.rubroId());
        long valor = valor(s);

        String regla = null;
        long faltante = 0;
        long saldoActor = saldoActor(s.actorId());
        if (valor > saldoActor) {
            regla = "C2";
            faltante = valor - saldoActor;
        } else if (rubro.asignado() + valor > rubro.tope()) {
            regla = "C1";
            faltante = rubro.asignado() + valor - rubro.tope();
        }

        Asignacion nueva = new Asignacion(0, s.actorId(), s.rubroId(), texto(s.proveedor(), "el proveedor"),
                texto(s.municipio(), "el municipio"), texto(s.item(), "el ítem"), s.cantidad(), s.precioUnitario(), valor,
                texto(s.acto(), "el acto que justifica el contrato"), regla, faltante);
        long id = insertar(null, """
                INSERT INTO asignacion (actor_id, rubro_id, proveedor, municipio, item, cantidad, precio_unitario,
                                        valor, acto, regla, faltante)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, nueva.actorId(), nueva.rubroId(), nueva.proveedor(), nueva.municipio(), nueva.item(),
                nueva.cantidad(), nueva.precioUnitario(), valor, nueva.acto(), regla, faltante);
        sellar(rol, "asignación #%d %s | actor #%d | rubro #%d | valor %d%s".formatted(id,
                regla == null ? "aceptada" : "bloqueada", s.actorId(), s.rubroId(), valor,
                regla == null ? "" : " | regla %s | faltan %d".formatted(regla, faltante)));
        return asignacion(id);
    }

    @Transactional(readOnly = true)
    public Cuadre cuadre() {
        // Una sola sentencia: total, porcentajes y asignado salen del mismo instante.
        long[] total = {0};
        List<Rubro> rubros = jdbc.query("""
                SELECT r.id, r.nombre, r.porcentaje_pb, t.total,
                       COALESCE((SELECT sum(a.valor) FROM asignacion a WHERE a.rubro_id = r.id AND a.regla IS NULL), 0) AS asignado
                FROM (SELECT COALESCE(sum(valor), 0)::bigint AS total FROM compromiso WHERE vigente) t
                LEFT JOIN rubro r ON true
                ORDER BY r.id
                """, (rs, n) -> {
                    total[0] = rs.getLong("total");
                    int pb = rs.getInt("porcentaje_pb");
                    return new Rubro(rs.getLong("id"), rs.getString("nombre"), pb, Rubro.tope(total[0], pb), rs.getLong("asignado"));
                }).stream().filter(r -> r.nombre() != null).toList();
        int repartido = rubros.stream().mapToInt(Rubro::porcentajePb).sum();
        return new Cuadre(total[0], Rubro.CIEN_POR_CIENTO - repartido, rubros);
    }

    public List<Map<String, Object>> actores() {
        return jdbc.queryForList("""
                SELECT a.id, a.nombre, a.tipo,
                       COALESCE((SELECT sum(c.valor) FROM compromiso c WHERE c.actor_id = a.id AND c.vigente), 0)::bigint AS comprometido,
                       COALESCE((SELECT sum(s.valor) FROM asignacion s WHERE s.actor_id = a.id AND s.regla IS NULL), 0)::bigint AS asignado
                FROM actor a ORDER BY a.id
                """);
    }

    public List<Map<String, Object>> compromisos() {
        return jdbc.queryForList("SELECT id, actor_id AS \"actorId\", valor, respaldo, vigente FROM compromiso ORDER BY id DESC");
    }

    public List<Asignacion> asignaciones() {
        return jdbc.query("SELECT * FROM asignacion ORDER BY id DESC LIMIT 500", CupoService::mapear);
    }

    private Asignacion asignacion(long id) {
        return jdbc.queryForObject("SELECT * FROM asignacion WHERE id = ?", CupoService::mapear, id);
    }

    private static Asignacion mapear(java.sql.ResultSet rs, int fila) throws java.sql.SQLException {
        return new Asignacion(rs.getLong("id"), rs.getLong("actor_id"), rs.getLong("rubro_id"), rs.getString("proveedor"),
                rs.getString("municipio"), rs.getString("item"), rs.getLong("cantidad"), rs.getLong("precio_unitario"),
                rs.getLong("valor"), rs.getString("acto"), rs.getString("regla"), rs.getLong("faltante"));
    }

    private void bloquear() {
        jdbc.queryForObject("SELECT id FROM emergencia WHERE id = 1 FOR UPDATE", Integer.class);
    }

    private long total() {
        return jdbc.queryForObject("SELECT COALESCE(sum(valor), 0)::bigint FROM compromiso WHERE vigente", Long.class);
    }

    private long saldoActor(long actorId) {
        return jdbc.queryForObject("""
                SELECT COALESCE((SELECT sum(valor) FROM compromiso WHERE actor_id = ? AND vigente), 0)::bigint
                     - COALESCE((SELECT sum(valor) FROM asignacion WHERE actor_id = ? AND regla IS NULL), 0)::bigint
                """, Long.class, actorId, actorId);
    }

    private void exigirReserva(int puntosPb) {
        int reserva = cuadre().reservaPb();
        if (puntosPb > reserva) {
            throw new ReglaIncumplida("C3", "la reserva solo tiene %d puntos básicos".formatted(reserva), 0);
        }
    }

    private String cambiarPuntos(Rubro rubro, int nuevo) {
        jdbc.update("UPDATE rubro SET porcentaje_pb = ? WHERE id = ?", nuevo, rubro.id());
        return " | rubro #%d: %d -> %d".formatted(rubro.id(), rubro.porcentajePb(), nuevo);
    }

    private void exigirExiste(String tabla, long id) {
        if (!jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM " + tabla + " WHERE id = ?)", Boolean.class, id)) {
            throw new IllegalArgumentException("no existe el " + tabla + " " + id);
        }
    }

    private long insertar(String siDuplicado, String sql, Object... args) {
        try {
            return jdbc.queryForObject(sql, Long.class, args);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException(siDuplicado, e);
        }
    }

    private void sellar(String rol, String detalle) {
        ledger.append(detalle + " | rol " + texto(rol, "el rol"));
    }

    private static Rubro buscar(Cuadre cuadre, long id) {
        return cuadre.rubros().stream().filter(r -> r.id() == id).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no existe el rubro " + id));
    }

    private static long valor(SolicitudAsignacion s) {
        if (s.cantidad() <= 0 || s.precioUnitario() <= 0 || s.cantidad() > VALOR_MAXIMO / s.precioUnitario()) {
            throw new IllegalArgumentException("la cantidad y el precio deben ser mayores que cero y razonables");
        }
        return s.cantidad() * s.precioUnitario();
    }

    private static String texto(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("falta " + campo);
        }
        return valor.strip();
    }
}
