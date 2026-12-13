package com.hackcroma.llamadas.application;

import com.hackcroma.llamadas.domain.Denuncia;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Arma la denuncia asistida de una llamada (ver {@link Denuncia}). Solo lee: no sella nada ni la envía a ninguna
 * entidad. No lee el código de familia ni la huella del teléfono.
 */
@Service
public class DenunciaService {

    private final JdbcTemplate jdbc;

    public DenunciaService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Denuncia.Borrador preparar(long llamadaId) {
        Map<String, Object> c = jdbc.queryForList("""
                SELECT l.veredicto, l.respuesta, l.cantidad_esperada, l.cantidad_reportada,
                       (l.respondida_en AT TIME ZONE 'America/Bogota')::date AS dia_respuesta,
                       f.id AS factura_id, f.numero, f.cufe, f.fecha AS fecha_factura, f.cantidad AS cantidad_facturada,
                       f.total, f.estado AS estado_factura,
                       a.id AS asignacion_id, a.municipio, a.item, a.unidad, a.proveedor, a.acto,
                       ac.nombre AS actor, r.nombre AS rubro
                FROM llamada l JOIN factura f ON f.id = l.factura_id JOIN asignacion a ON a.id = f.asignacion_id
                JOIN actor ac ON ac.id = a.actor_id JOIN rubro r ON r.id = a.rubro_id
                WHERE l.id = ?""", llamadaId).stream().findFirst()
                .orElseThrow(() -> new IllegalArgumentException("no existe la llamada " + llamadaId));
        String veredicto = veredicto((String) c.get("veredicto"), (String) c.get("respuesta"));
        if (!Denuncia.VEREDICTOS.contains(veredicto)) {
            return Denuncia.noAplica(llamadaId, veredicto);
        }
        long factura = (Long) c.get("factura_id");
        // El bloque que selló la respuesta: «llamada #<id> | factura #… | respuesta …».
        Map<String, Object> bloque = jdbc.queryForList("""
                SELECT id, hash FROM ledger_entries WHERE content LIKE ? AND hash IS NOT NULL ORDER BY id DESC LIMIT 1""",
                "llamada #" + llamadaId + " |%").stream().findFirst().orElse(Map.of());
        Long alerta = jdbc.queryForList("""
                SELECT id FROM alerta WHERE factura_id = ? AND tipo IN ('beneficiario_no_recibio', 'entrega_incompleta')
                ORDER BY (estado = 'abierta') DESC, id DESC LIMIT 1""", Long.class, factura).stream().findFirst().orElse(null);
        return Denuncia.armar(new Denuncia.Hechos(llamadaId, veredicto, (String) c.get("municipio"), (String) c.get("rubro"),
                (String) c.get("item"), (String) c.get("unidad"), (String) c.get("actor"), (String) c.get("proveedor"),
                (Long) c.get("asignacion_id"), (String) c.get("acto"), factura, (String) c.get("numero"),
                (String) c.get("cufe"), fecha(c.get("fecha_factura")), (Long) c.get("cantidad_facturada"),
                (Long) c.get("total"), (String) c.get("estado_factura"), (Long) c.get("cantidad_esperada"),
                (Long) c.get("cantidad_reportada"), fecha(c.get("dia_respuesta")), (Long) bloque.get("id"),
                (String) bloque.get("hash"), alerta));
    }

    /** Llamadas anteriores al cotejo (V13) solo tienen la respuesta: «no» e «incompleto» equivalen. */
    private static String veredicto(String veredicto, String respuesta) {
        if (veredicto != null) {
            return veredicto;
        }
        return "no".equals(respuesta) ? "no_recibio" : "incompleto".equals(respuesta) ? "entrega_incompleta" : null;
    }

    private static LocalDate fecha(Object valor) {
        return valor instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) valor;
    }
}
