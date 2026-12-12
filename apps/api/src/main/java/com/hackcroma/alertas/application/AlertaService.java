package com.hackcroma.alertas.application;

import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.shared.Movimientos;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Una persona decide cada alerta, con justificación (R6). */
@Service
public class AlertaService {

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final CupoService cupo;

    public AlertaService(JdbcTemplate jdbc, Movimientos movimientos, CupoService cupo) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.cupo = cupo;
    }

    public List<Alerta> listar() {
        return jdbc.query("""
                SELECT l.*, CASE
                         WHEN l.proveedor_id IS NOT NULL THEN p.razon_social
                         WHEN l.asignacion_id IS NOT NULL THEN a.item || ', ' || a.proveedor
                         ELSE 'Factura ' || f.numero || ', ' || af.proveedor END AS sobre
                FROM alerta l
                LEFT JOIN proveedor p ON p.id = l.proveedor_id
                LEFT JOIN asignacion a ON a.id = l.asignacion_id
                LEFT JOIN factura f ON f.id = l.factura_id
                LEFT JOIN asignacion af ON af.id = f.asignacion_id
                ORDER BY l.id DESC LIMIT 500
                """, (rs, n) -> new Alerta(rs.getLong("id"), rs.getString("tipo"), rs.getObject("proveedor_id", Long.class),
                rs.getObject("asignacion_id", Long.class), rs.getObject("factura_id", Long.class), rs.getString("sobre"),
                rs.getString("evidencia"), rs.getString("estado"), rs.getString("justificacion"),
                instante(rs.getObject("creada_en", OffsetDateTime.class)),
                instante(rs.getObject("resuelta_en", OffsetDateTime.class))));
    }

    /**
     * Liberar deja seguir cuando no quedan más alertas abiertas. Confirmar rechaza el
     * proveedor, la asignación o la factura y cierra sus demás alertas.
     */
    @Transactional
    public void resolver(long id, boolean liberar, String justificacion, String rol) {
        if (!"revisor".equals(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "solo el revisor resuelve alertas");
        }
        movimientos.bloquear();
        String razon = Movimientos.texto(justificacion, "la justificación");
        Alerta alerta = listarUna(id);
        String sobre = alerta.proveedorId() != null ? "proveedor" : alerta.asignacionId() != null ? "asignacion" : "factura";
        long entidad = alerta.proveedorId() != null ? alerta.proveedorId()
                : alerta.asignacionId() != null ? alerta.asignacionId() : alerta.facturaId();

        jdbc.update("UPDATE alerta SET estado = ?, justificacion = ?, resuelta_en = now() WHERE estado = 'abierta' AND "
                        + (liberar ? "id = ?" : sobre + "_id = ?"),
                liberar ? "liberada" : "confirmada", razon, liberar ? id : entidad);
        movimientos.sellar(rol, "alerta #%d %s | %s #%d | motivo: %s"
                .formatted(id, liberar ? "liberada" : "confirmada", sobre, entidad, razon));

        if (!liberar) {
            jdbc.update("UPDATE " + sobre + " SET estado = ? WHERE id = ?",
                    sobre.equals("proveedor") ? "rechazado" : "rechazada", entidad);
            return;
        }
        boolean quedan = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM alerta WHERE estado = 'abierta' AND " + sobre + "_id = ?)", Boolean.class, entidad);
        if (!quedan && sobre.equals("proveedor")) {
            jdbc.update("UPDATE proveedor SET estado = 'aprobado' WHERE id = ?", entidad);
        } else if (!quedan && sobre.equals("asignacion")) {
            cupo.aceptarRevisada(entidad, rol);
        }
    }

    private Alerta listarUna(long id) {
        return jdbc.query("SELECT * FROM alerta WHERE id = ? AND estado = 'abierta'",
                (rs, n) -> new Alerta(id, rs.getString("tipo"), rs.getObject("proveedor_id", Long.class),
                        rs.getObject("asignacion_id", Long.class), rs.getObject("factura_id", Long.class), null, null, "abierta",
                        null, null, null), id)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("no hay una alerta abierta con ese id"));
    }

    private static Instant instante(OffsetDateTime fecha) {
        return fecha == null ? null : fecha.toInstant();
    }
}
