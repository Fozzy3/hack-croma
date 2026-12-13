package com.hackcroma.cupo.application;

import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.Rubro;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El cuadre como estaba en un instante: topes por rubro, compromisos por actor, asignado, facturado, pagado y saldos.
 *
 * <p>Sale de {@code historia_cuadre} (V26): una foto de cada fila de actor, compromiso, rubro, asignación y factura
 * cada vez que cambia, escrita por disparadores con la hora de la transacción. Para un instante se toma la última foto
 * de cada fila hasta ese instante y se suma igual que {@link CupoService#cuadre()}. Con la fecha de hoy da lo mismo que
 * el cuadre en vivo.
 *
 * <p>Lo que existía antes de la migración entra con su estado de hoy (ver V26): para esas fechas la respuesta trae
 * {@code exacto = false} y una nota.
 */
@Service
public class CuadreHistorico {

    public static final ZoneId BOGOTA = ZoneId.of("America/Bogota");

    /** Última foto de cada fila hasta :t. El orden por id desempata las fotos de una misma transacción. */
    private static final String FOTOS = """
            WITH h AS (
              SELECT DISTINCT ON (tabla, fila_id) tabla, datos FROM historia_cuadre
              WHERE en <= :t ORDER BY tabla, fila_id, en DESC, id DESC
            ), comp AS (
              SELECT (datos->>'actor_id')::bigint AS actor_id, (datos->>'valor')::bigint AS valor FROM h
              WHERE tabla = 'compromiso' AND (datos->>'vigente')::boolean AND coalesce((datos->>'verificado')::boolean, true)
            ), asig AS (
              SELECT (datos->>'id')::bigint AS id, (datos->>'actor_id')::bigint AS actor_id,
                     (datos->>'rubro_id')::bigint AS rubro_id, (datos->>'valor')::bigint AS valor, datos->>'estado' AS estado
              FROM h WHERE tabla = 'asignacion'
            ), fac AS (
              SELECT (datos->>'asignacion_id')::bigint AS asignacion_id, (datos->>'total')::bigint AS total,
                     datos->>'estado' AS estado
              FROM h WHERE tabla = 'factura'
            )
            """;

    private static final String RUBROS = FOTOS + """
            , rub AS (
              SELECT (datos->>'id')::bigint AS id, datos->>'nombre' AS nombre, (datos->>'porcentaje_pb')::int AS porcentaje_pb,
                     coalesce(datos->>'ciiu', '') AS ciiu
              FROM h WHERE tabla = 'rubro'
            )
            SELECT r.id, r.nombre, r.porcentaje_pb, r.ciiu, t.total,
                   coalesce((SELECT sum(a.valor) FROM asig a WHERE a.rubro_id = r.id AND a.estado = 'aceptada'), 0)::bigint AS asignado,
                   coalesce((SELECT sum(f.total) FROM fac f JOIN asig a ON a.id = f.asignacion_id
                             WHERE a.rubro_id = r.id AND f.estado IN ('registrada', 'pagada')), 0)::bigint AS facturado,
                   coalesce((SELECT sum(f.total) FROM fac f JOIN asig a ON a.id = f.asignacion_id
                             WHERE a.rubro_id = r.id AND f.estado = 'pagada'), 0)::bigint AS pagado
            FROM (SELECT coalesce(sum(valor), 0)::bigint AS total FROM comp) t
            LEFT JOIN rub r ON true
            ORDER BY r.id
            """;

    private static final String ACTORES = FOTOS + """
            , act AS (
              SELECT (datos->>'id')::bigint AS id, datos->>'nombre' AS nombre, datos->>'tipo' AS tipo FROM h WHERE tabla = 'actor'
            )
            SELECT x.id, x.nombre, x.tipo,
                   coalesce((SELECT sum(c.valor) FROM comp c WHERE c.actor_id = x.id), 0)::bigint AS comprometido,
                   coalesce((SELECT sum(a.valor) FROM asig a WHERE a.actor_id = x.id AND a.estado = 'aceptada'), 0)::bigint AS asignado
            FROM act x ORDER BY x.id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public CuadreHistorico(JdbcTemplate jdbc) {
        this.jdbc = new NamedParameterJdbcTemplate(jdbc);
    }

    /** El reloj de la base, no el de la API: las fotos llevan la hora de la base y "ahora" debe incluir la última. */
    public Instant ahora() {
        return jdbc.getJdbcTemplate().queryForObject("SELECT clock_timestamp()", OffsetDateTime.class).toInstant();
    }

    /** Lo que responde GET /cupo/cuadre. */
    public record Foto(Instant fecha, boolean exacto, String nota, Cuadre cuadre, List<Map<String, Object>> actores,
                       Map<String, Object> ultimoBloque) {
    }

    /** Una sola transacción de solo lectura: las tres consultas ven las mismas fotos. */
    @Transactional(readOnly = true)
    public Foto en(Instant instante) {
        Map<String, Object> t = Map.of("t", OffsetDateTime.ofInstant(instante, ZoneOffset.UTC));
        long[] total = {0};
        List<Rubro> rubros = jdbc.query(RUBROS, t, (rs, n) -> {
            total[0] = rs.getLong("total");
            int pb = rs.getInt("porcentaje_pb");
            return new Rubro(rs.getLong("id"), rs.getString("nombre"), pb, rs.getString("ciiu"), Rubro.tope(total[0], pb),
                    rs.getLong("asignado"), rs.getLong("facturado"), rs.getLong("pagado"));
        }).stream().filter(r -> r.nombre() != null).toList();
        int repartido = rubros.stream().mapToInt(Rubro::porcentajePb).sum();
        Cuadre cuadre = new Cuadre(total[0], Rubro.CIEN_POR_CIENTO - repartido, rubros);

        List<Map<String, Object>> actores = jdbc.queryForList(ACTORES, t).stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>(a);
            m.put("saldo", (Long) a.get("comprometido") - (Long) a.get("asignado"));
            return m;
        }).toList();

        Map<String, Object> bloque = jdbc.queryForList("""
                SELECT id, hash, created_at AS en FROM ledger_entries WHERE created_at <= :t AND hash IS NOT NULL
                ORDER BY id DESC LIMIT 1""", t).stream().findFirst().orElse(null);

        Instant respaldo = jdbc.query("SELECT max(registrada_en) FROM historia_cuadre WHERE respaldo", Map.of(),
                rs -> rs.next() && rs.getObject(1) != null ? rs.getObject(1, OffsetDateTime.class).toInstant() : null);
        boolean exacto = respaldo == null || !instante.isBefore(respaldo);
        String nota = exacto ? null
                : ("La historia se guarda desde el %s. Antes de esa fecha, lo que ya existía aparece con su estado de ese "
                        + "día: compromisos verificados, puntos de los rubros y estados de asignaciones y facturas pueden "
                        + "haber cambiado después de la fecha pedida.").formatted(respaldo.atZone(BOGOTA).toLocalDateTime());
        return new Foto(instante, exacto, nota, cuadre, actores, bloque);
    }

    /**
     * {@code 2026-12-12T10:30} (hora de Bogotá, con o sin segundos) o un instante con zona ({@code ...Z}, {@code -05:00}).
     * Vacío es ahora. No se aceptan fechas futuras: el cuadre de mañana todavía no existe.
     */
    public static Instant leerFecha(String crudo, Instant ahora) {
        if (crudo == null || crudo.isBlank()) {
            return ahora;
        }
        String s = crudo.trim();
        Instant instante;
        try {
            instante = OffsetDateTime.parse(s).toInstant();
        } catch (DateTimeParseException e) {
            try {
                instante = LocalDateTime.parse(s).atZone(BOGOTA).toInstant();
            } catch (DateTimeParseException e2) {
                throw new IllegalArgumentException("la fecha va como AAAA-MM-DDTHH:mm, en hora de Bogotá");
            }
        }
        if (instante.isAfter(ahora)) {
            throw new IllegalArgumentException("la fecha no puede ser futura");
        }
        return instante;
    }
}
