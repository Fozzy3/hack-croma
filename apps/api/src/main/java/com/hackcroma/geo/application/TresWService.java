package com.hackcroma.geo.application;

import com.hackcroma.cupo.domain.CompraDuplicada;
import com.hackcroma.cupo.domain.Geografia;
import com.hackcroma.geo.GeoModule;
import com.hackcroma.geo.domain.TresW;
import com.hackcroma.shared.Parecido;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Arma el 3W por municipio (ver {@link TresW}) con las asignaciones aceptadas o en revisión y las entregas
 * reportadas. Solo lee. Las compras duplicadas entre actores salen con la misma regla que abre la alerta al asignar
 * ({@link CompraDuplicada}), así el mapa y la alerta no se contradicen.
 *
 * ponytail: agrupa en memoria; con decenas de miles de asignaciones, agregar en SQL por municipio.
 */
@Service
@GeoModule
public class TresWService {

    private static final List<String> TIPOS_ALERTA = List.of(CompraDuplicada.TIPO, CompraDuplicada.TIPO_ANTERIOR);

    private final JdbcTemplate jdbc;
    private final int ventanaDias;

    public TresWService(JdbcTemplate jdbc, @Value("${tres-w.ventana-dias:30}") int ventanaDias) {
        if (ventanaDias < 1) {
            throw new IllegalArgumentException("tres-w.ventana-dias debe ser al menos 1");
        }
        this.jdbc = jdbc;
        this.ventanaDias = ventanaDias;
    }

    /** `rubro` es el id o el nombre del rubro; en las entregas se compara con el tipo de ayuda («Agua» ↔ agua). */
    @Transactional(readOnly = true)
    public TresW armar(LocalDate desde, LocalDate hasta, String rubro) {
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new IllegalArgumentException("«desde» no puede ser posterior a «hasta»");
        }
        String nombreRubro = nombreRubro(rubro);
        Map<String, Grupo> grupos = new LinkedHashMap<>();
        for (Fila a : asignaciones(desde, hasta, nombreRubro)) {
            grupo(grupos, a.municipio()).asignaciones.add(a);
        }
        for (Map<String, Object> e : entregas(desde, hasta, nombreRubro)) {
            grupo(grupos, (String) e.get("municipio")).entregas.add(e);
        }
        List<TresW.Municipio> municipios = grupos.values().stream().map(this::municipio)
                .sorted(Comparator.comparingLong(TresW.Municipio::valor).reversed()
                        .thenComparing(Comparator.comparingLong(TresW.Municipio::entregas).reversed())
                        .thenComparing(TresW.Municipio::municipio))
                .toList();
        return new TresW(desde, hasta, nombreRubro, ventanaDias, municipios);
    }

    public int ventanaDias() {
        return ventanaDias;
    }

    private record Fila(long id, long actorId, String actor, String tipoActor, String rubro, String municipio, String item,
                        String unidad, long cantidad, long valor, String estado, LocalDate dia) {
    }

    /** Lo de un municipio. La clave es el municipio DIVIPOLA si el nombre lleva a uno solo; si no, el texto limpio. */
    private static final class Grupo {
        final String municipio;
        final String departamento;
        final Double lat;
        final Double lon;
        final List<Fila> asignaciones = new ArrayList<>();
        final List<Map<String, Object>> entregas = new ArrayList<>();

        Grupo(String municipio, String departamento, Double lat, Double lon) {
            this.municipio = municipio;
            this.departamento = departamento;
            this.lat = lat;
            this.lon = lon;
        }
    }

    private static Grupo grupo(Map<String, Grupo> grupos, String texto) {
        var ubicado = Geografia.ubicar(texto);
        String clave = ubicado.map(m -> m.nombre() + "|" + m.departamento()).orElse(Parecido.limpiar(texto));
        return grupos.computeIfAbsent(clave, k -> ubicado
                .map(m -> new Grupo(m.nombre(), m.departamento(), m.lat(), m.lon()))
                .orElseGet(() -> new Grupo(texto.strip(), null, null, null)));
    }

    private TresW.Municipio municipio(Grupo g) {
        List<TresW.Actividad> actividades = new ArrayList<>();
        // Asignaciones: una fila por actor, rubro, ítem y unidad.
        Map<List<Object>, List<Fila>> porQue = new LinkedHashMap<>();
        g.asignaciones.forEach(a -> porQue.computeIfAbsent(List.of(a.actorId(), a.rubro(), Parecido.limpiar(a.item()),
                Objects.toString(a.unidad(), "")), k -> new ArrayList<>()).add(a));
        porQue.values().forEach(filas -> {
            Fila f = filas.getFirst();
            actividades.add(new TresW.Actividad(f.actor(), f.tipoActor(), "asignacion", f.rubro(), f.item(),
                    filas.stream().mapToLong(Fila::cantidad).sum(), f.unidad(), filas.stream().mapToLong(Fila::valor).sum(),
                    filas.size(), (int) filas.stream().filter(x -> "revision".equals(x.estado())).count(),
                    filas.stream().map(Fila::dia).min(Comparator.naturalOrder()).orElse(null),
                    filas.stream().map(Fila::dia).max(Comparator.naturalOrder()).orElse(null)));
        });
        // Entregas: ya vienen agregadas por actor y tipo de ayuda.
        g.entregas.forEach(e -> actividades.add(new TresW.Actividad((String) e.get("actor"), (String) e.get("tipo_actor"),
                "entrega", (String) e.get("ayuda"), (String) e.get("ayuda"), ((Number) e.get("entregas")).longValue(),
                "entregas", null, ((Number) e.get("lotes")).intValue(), 0, fecha(e.get("desde")), fecha(e.get("hasta")))));
        actividades.sort(Comparator.comparing(TresW.Actividad::quien).thenComparing(TresW.Actividad::fuente)
                .thenComparing(TresW.Actividad::que));

        TreeSet<String> actores = new TreeSet<>();
        actividades.forEach(a -> actores.add(a.quien()));
        long entregas = g.entregas.stream().mapToLong(e -> ((Number) e.get("entregas")).longValue()).sum();
        LocalDate desde = actividades.stream().map(TresW.Actividad::desde).filter(Objects::nonNull).min(Comparator.naturalOrder()).orElse(null);
        LocalDate hasta = actividades.stream().map(TresW.Actividad::hasta).filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null);
        return new TresW.Municipio(g.municipio, g.departamento, g.lat, g.lon, List.copyOf(actores),
                g.asignaciones.stream().mapToLong(Fila::valor).sum(), g.asignaciones.size(), entregas, desde, hasta,
                actividades, duplicadas(g.asignaciones));
    }

    /** Cada asignación contra las anteriores del municipio: otro actor, mismo rubro, ítem parecido, dentro de la ventana. */
    private List<TresW.Duplicada> duplicadas(List<Fila> filas) {
        List<Fila> orden = filas.stream().sorted(Comparator.comparing(Fila::dia).thenComparingLong(Fila::id)).toList();
        List<TresW.Duplicada> pares = new ArrayList<>();
        for (int j = 0; j < orden.size(); j++) {
            Fila nueva = orden.get(j);
            for (int i = j - 1; i >= 0; i--) {
                Fila previa = orden.get(i);
                long dias = ChronoUnit.DAYS.between(previa.dia(), nueva.dia());
                if (dias > ventanaDias) {
                    break;
                }
                if (previa.actorId() != nueva.actorId() && previa.rubro().equals(nueva.rubro())
                        && CompraDuplicada.parecidos(previa.item(), nueva.item())) {
                    pares.add(new TresW.Duplicada(nueva.rubro(), previa.actor(), previa.id(), previa.item(), previa.dia(),
                            nueva.actor(), nueva.id(), nueva.item(), nueva.dia(), dias, alerta(nueva.id())));
                    break;   // la más reciente basta: con una ya se coordina
                }
            }
        }
        return pares;
    }

    private Long alerta(long asignacion) {
        return jdbc.queryForList("SELECT id FROM alerta WHERE asignacion_id = ? AND tipo IN (?, ?) ORDER BY id DESC LIMIT 1",
                Long.class, asignacion, TIPOS_ALERTA.get(0), TIPOS_ALERTA.get(1)).stream().findFirst().orElse(null);
    }

    private List<Fila> asignaciones(LocalDate desde, LocalDate hasta, String rubro) {
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM (
                  SELECT a.id, a.actor_id, c.nombre AS actor, c.tipo AS tipo_actor, r.nombre AS rubro, a.municipio, a.item,
                         a.unidad, a.cantidad, a.valor, a.estado, (a.creada_en AT TIME ZONE 'America/Bogota')::date AS dia
                  FROM asignacion a JOIN actor c ON c.id = a.actor_id JOIN rubro r ON r.id = a.rubro_id
                  WHERE a.estado IN ('aceptada', 'revision')) x WHERE true""");
        List<Object> args = new ArrayList<>();
        filtros(sql, args, "x.dia", desde, hasta);
        if (rubro != null) {
            sql.append(" AND lower(x.rubro) = lower(?)");
            args.add(rubro);
        }
        return jdbc.query(sql.append(" ORDER BY x.id").toString(), (rs, n) -> new Fila(rs.getLong("id"), rs.getLong("actor_id"),
                rs.getString("actor"), rs.getString("tipo_actor"), rs.getString("rubro"), rs.getString("municipio"),
                rs.getString("item"), rs.getString("unidad"), rs.getLong("cantidad"), rs.getLong("valor"), rs.getString("estado"),
                rs.getObject("dia", LocalDate.class)), args.toArray());
    }

    /** Agregadas por actor, municipio y tipo de ayuda. Sin seudónimos: solo cuántas. */
    private List<Map<String, Object>> entregas(LocalDate desde, LocalDate hasta, String rubro) {
        StringBuilder sql = new StringBuilder("""
                SELECT c.nombre AS actor, c.tipo AS tipo_actor, e.municipio, e.tipo AS ayuda, count(*) AS entregas,
                       count(DISTINCT e.lote_id) AS lotes, min(e.fecha) AS desde, max(e.fecha) AS hasta
                FROM entrega e JOIN actor c ON c.id = e.actor_id WHERE true""");
        List<Object> args = new ArrayList<>();
        filtros(sql, args, "e.fecha", desde, hasta);
        if (rubro != null) {
            sql.append(" AND e.tipo = ?");
            args.add(Parecido.limpiar(rubro));
        }
        sql.append(" GROUP BY c.nombre, c.tipo, e.divipola, e.municipio, e.tipo ORDER BY e.municipio, c.nombre");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    private static void filtros(StringBuilder sql, List<Object> args, String columna, LocalDate desde, LocalDate hasta) {
        if (desde != null) {
            sql.append(" AND ").append(columna).append(" >= ?");
            args.add(desde);
        }
        if (hasta != null) {
            sql.append(" AND ").append(columna).append(" <= ?");
            args.add(hasta);
        }
    }

    private String nombreRubro(String rubro) {
        if (rubro == null || rubro.isBlank()) {
            return null;
        }
        String r = rubro.strip();
        if (r.matches("\\d{1,18}")) {
            return jdbc.queryForList("SELECT nombre FROM rubro WHERE id = ?", String.class, Long.parseLong(r)).stream()
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("no existe el rubro " + r));
        }
        return r;
    }

    private static LocalDate fecha(Object valor) {
        return valor instanceof java.sql.Date d ? d.toLocalDate() : (LocalDate) valor;
    }
}
