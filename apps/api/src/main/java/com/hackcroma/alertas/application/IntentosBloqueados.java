package com.hackcroma.alertas.application;

import com.hackcroma.cupo.application.FasesUrgencia;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Radar de intentos frenados: cada operación que una regla bloqueó (409) o retuvo para revisión queda en
 * `intento_bloqueado`, con el monto que no se giró.
 *
 * Se escribe en una transacción NUEVA (REQUIRES_NEW): si la operación de negocio se revierte, el intento queda. No
 * mueve dinero, no sella en la cadena y nunca cambia la respuesta: si falla, solo se registra en el log.
 *
 * No cuenta los simulacros (`/ataca`, esquema `simulacro_*`) ni el simulador de fases: esos se deshacen solos, y la
 * transacción nueva abriría otra conexión con el `search_path` de siempre, o sea que escribiría en `public`.
 */
@Component
public class IntentosBloqueados {

    private static final Logger log = LoggerFactory.getLogger(IntentosBloqueados.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate nueva;

    public IntentosBloqueados(JdbcTemplate jdbc, PlatformTransactionManager transacciones) {
        this.jdbc = jdbc;
        this.nueva = new TransactionTemplate(transacciones);
        this.nueva.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record PorGrupo(String nombre, long intentos, long pesos) {
    }

    /** Lo que muestra el contador: pesos que no se giraron y en cuántos intentos. */
    public record Protegido(long pesosProtegidos, long intentos, long bloqueos, long retenciones,
                            List<PorGrupo> porRegla, List<PorGrupo> porMunicipio, Instant desde) {
    }

    /**
     * Una regla bloqueó la operación. `entidad` e `id` (asignacion o factura) dicen de dónde sacar el monto, el
     * actor y el proveedor; si no se saben, o la fila se revirtió, el monto es lo que faltaba.
     */
    public void bloqueo(String regla, long faltante, String entidad, Long id) {
        guardar("bloqueo", regla, faltante, entidad, id);
    }

    /** Una operación quedó en revisión: la regla es la alerta que la retuvo (colusión en rojo primero). */
    public void retencion(String entidad, long id) {
        guardar("retencion", null, 0, entidad, id);
    }

    /**
     * Los pesos cuentan una vez por operación: la factura que quedó en rojo al registrarla y después se intentó
     * pagar es un solo monto protegido, aunque sean dos intentos.
     */
    public Protegido protegido() {
        Map<String, Object> total = jdbc.queryForMap(UNICOS.formatted("") + """
                SELECT (SELECT COALESCE(sum(monto), 0) FROM unicos) AS pesos, count(*) AS intentos,
                       count(*) FILTER (WHERE tipo = 'bloqueo') AS bloqueos,
                       count(*) FILTER (WHERE tipo = 'retencion') AS retenciones, min(momento) AS desde
                FROM intento_bloqueado""");
        List<PorGrupo> porRegla = jdbc.query(UNICOS.formatted(", i.regla") + """
                SELECT i.regla AS nombre, i.intentos, COALESCE(u.pesos, 0) AS pesos
                FROM (SELECT regla, count(*) AS intentos FROM intento_bloqueado GROUP BY regla) i
                LEFT JOIN (SELECT regla, sum(monto) AS pesos FROM unicos GROUP BY regla) u USING (regla)
                ORDER BY pesos DESC, intentos DESC, nombre""", IntentosBloqueados::grupo);
        List<PorGrupo> porMunicipio = jdbc.query(UNICOS.formatted(", i.municipio") + """
                SELECT i.municipio AS nombre, i.intentos, COALESCE(u.pesos, 0) AS pesos
                FROM (SELECT municipio, count(*) AS intentos FROM intento_bloqueado WHERE municipio IS NOT NULL GROUP BY municipio) i
                LEFT JOIN (SELECT municipio, sum(monto) AS pesos FROM unicos GROUP BY municipio) u USING (municipio)
                ORDER BY pesos DESC, intentos DESC, nombre""", IntentosBloqueados::grupo);
        OffsetDateTime desde = (OffsetDateTime) convertir(total.get("desde"));
        return new Protegido(((Number) total.get("pesos")).longValue(), ((Number) total.get("intentos")).longValue(),
                ((Number) total.get("bloqueos")).longValue(), ((Number) total.get("retenciones")).longValue(),
                porRegla, porMunicipio, desde == null ? null : desde.toInstant());
    }

    /**
     * Una fila por operación con su monto mayor. Reintentar no infla la cuenta: la misma factura es el mismo CUFE, y la
     * misma compra, los mismos actor, rubro, proveedor, municipio, ítem y cantidad.
     */
    private static final String UNICOS = """
            WITH unicos AS (
                SELECT max(i.monto) AS monto%1$s
                FROM intento_bloqueado i
                LEFT JOIN factura f ON f.id = i.factura_id
                LEFT JOIN asignacion a ON a.id = i.asignacion_id
                GROUP BY CASE
                    WHEN i.factura_id IS NOT NULL THEN 'f' || COALESCE(f.cufe, i.factura_id::text)
                    WHEN a.id IS NOT NULL THEN 'a' || row(a.actor_id, a.rubro_id, a.proveedor_id, lower(a.municipio),
                                                          lower(a.item), a.cantidad)::text
                    ELSE 'i' || COALESCE(i.asignacion_id::text, '-' || i.id) END%1$s
            )
            """;

    private static Object convertir(Object fecha) {
        if (fecha instanceof java.sql.Timestamp t) {
            return t.toInstant().atOffset(java.time.ZoneOffset.UTC);
        }
        return fecha;
    }

    private static PorGrupo grupo(java.sql.ResultSet rs, int n) throws java.sql.SQLException {
        return new PorGrupo(rs.getString("nombre"), rs.getLong("intentos"), rs.getLong("pesos"));
    }

    private void guardar(String tipo, String regla, long faltante, String entidad, Long id) {
        try {
            if (enSimulacro()) {
                return;
            }
            nueva.executeWithoutResult(estado -> insertar(tipo, regla, faltante, entidad, id));
        } catch (RuntimeException e) {
            log.warn("no se pudo registrar el intento bloqueado ({} {})", tipo, regla, e);
        }
    }

    /** Dentro de un simulacro o del simulador de fases: no se cuenta nada. */
    boolean enSimulacro() {
        if (TransactionSynchronizationManager.hasResource(FasesUrgencia.SIMULACION)) {
            return true;
        }
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            return false;
        }
        // Misma conexión que la transacción de quien llama: ve el search_path del simulacro si lo hay.
        String esquema = jdbc.queryForObject("SELECT current_schema()", String.class);
        return esquema != null && esquema.startsWith("simulacro_");
    }

    private void insertar(String tipo, String regla, long faltante, String entidad, Long id) {
        Long actor = null;
        Long proveedor = null;
        Long asignacion = null;
        Long factura = null;
        String municipio = null;
        long monto = Math.max(0, faltante);
        String modulo = regla != null && regla.startsWith("F") ? "facturas" : "cupo";
        String motivo = regla;

        if ("asignacion".equals(entidad) && id != null) {
            List<Map<String, Object>> filas = jdbc.queryForList(
                    "SELECT actor_id, proveedor_id, municipio, valor FROM asignacion WHERE id = ?", id);
            asignacion = id;
            if (!filas.isEmpty()) {
                Map<String, Object> a = filas.getFirst();
                actor = numero(a.get("actor_id"));
                proveedor = numero(a.get("proveedor_id"));
                municipio = (String) a.get("municipio");
                monto = numero(a.get("valor"));
            }
        } else if ("factura".equals(entidad) && id != null) {
            List<Map<String, Object>> filas = jdbc.queryForList("""
                    SELECT a.id AS asignacion_id, a.actor_id, a.proveedor_id, a.municipio, f.total
                    FROM factura f JOIN asignacion a ON a.id = f.asignacion_id WHERE f.id = ?""", id);
            factura = id;
            if (!filas.isEmpty()) {
                Map<String, Object> f = filas.getFirst();
                asignacion = numero(f.get("asignacion_id"));
                actor = numero(f.get("actor_id"));
                proveedor = numero(f.get("proveedor_id"));
                municipio = (String) f.get("municipio");
                monto = numero(f.get("total"));
            }
            modulo = "facturas";
        }

        if (motivo == null) {
            // Retención: la alerta que la frenó. La colusión en rojo es la que retiene por sí sola.
            List<String> tipos = jdbc.queryForList("SELECT tipo FROM alerta WHERE " + ("factura".equals(entidad)
                    ? "factura_id" : "asignacion_id") + " = ? AND estado = 'abierta' ORDER BY (tipo = 'colusion_rojo') DESC, id",
                    String.class, id);
            motivo = tipos.isEmpty() ? "revision" : tipos.getFirst();
        }
        if (motivo.startsWith("colusion")) {
            modulo = "colusion";
        }
        jdbc.update("""
                INSERT INTO intento_bloqueado (modulo, tipo, regla, monto, actor_id, proveedor_id, asignacion_id, factura_id, municipio)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""", modulo, tipo, motivo, monto, actor, proveedor, asignacion, factura, municipio);
    }

    private static Long numero(Object valor) {
        return valor == null ? null : ((Number) valor).longValue();
    }
}
