package com.hackcroma.beneficiarios.application;

import com.hackcroma.beneficiarios.BeneficiariosModule;
import com.hackcroma.beneficiarios.domain.Cobertura;
import com.hackcroma.beneficiarios.domain.Entregas;
import com.hackcroma.beneficiarios.domain.Entregas.Alerta;
import com.hackcroma.beneficiarios.domain.Entregas.Entrada;
import com.hackcroma.beneficiarios.domain.Entregas.Lote;
import com.hackcroma.beneficiarios.domain.Entregas.Registro;
import com.hackcroma.beneficiarios.domain.Entregas.Zona;
import com.hackcroma.beneficiarios.domain.Seudonimo;
import com.hackcroma.shared.Movimientos;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cada actor reporta sus entregas en lotes. Al guardar un lote se cruza con lo de los demás: el mismo
 * hogar (seudónimo) con la misma ayuda de dos o más actores dentro de la ventana abre `ayuda_duplicada`.
 * El lote se sella en la cadena con su SHA-256, nunca con los seudónimos.
 */
@Service
@BeneficiariosModule
public class BeneficiariosService {

    public static final int MAXIMO_POR_LOTE = 5000;
    private static final int TEXTO_ZONA = 120;

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final int ventanaDias;

    public BeneficiariosService(JdbcTemplate jdbc, Movimientos movimientos,
                                @Value("${beneficiarios.ventana-dias:30}") int ventanaDias) {
        if (ventanaDias < 1) {
            throw new IllegalArgumentException("beneficiarios.ventana-dias debe ser 1 o más");
        }
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.ventanaDias = ventanaDias;
    }

    public int ventanaDias() {
        return ventanaDias;
    }

    @Transactional
    public Lote registrar(Long actorId, List<Entrada> entradas, String rol) {
        return registrar(actorId, entradas, rol, false);
    }

    /** `sintetico` solo lo pone la carga de la demo: la API siempre guarda false. */
    @Transactional
    public Lote registrar(Long actorId, List<Entrada> entradas, String rol, boolean sintetico) {
        exigirRol(rol, "ordenador", "coordinador");
        if (actorId == null) {
            throw new IllegalArgumentException("falta el actor que entregó");
        }
        if (entradas == null || entradas.isEmpty()) {
            throw new IllegalArgumentException("el lote no trae entregas");
        }
        if (entradas.size() > MAXIMO_POR_LOTE) {
            throw new IllegalArgumentException("un lote lleva hasta %d entregas".formatted(MAXIMO_POR_LOTE));
        }
        movimientos.bloquear();
        String actor = jdbc.query("SELECT nombre FROM actor WHERE id = ?", (rs, n) -> rs.getString(1), actorId)
                .stream().findFirst().orElseThrow(() -> new IllegalArgumentException("no existe el actor " + actorId));

        List<Object[]> filas = new ArrayList<>(entradas.size());
        StringBuilder canonico = new StringBuilder();
        for (int i = 0; i < entradas.size(); i++) {
            Object[] fila = validar(entradas.get(i), i + 1);
            filas.add(fila);
            canonico.append(linea(actorId, (String) fila[0], (String) fila[1], (String) fila[3], (LocalDate) fila[4], (String) fila[5]));
        }
        String huella = sha256(canonico.toString());
        long lote = movimientos.insertar(null,
                "INSERT INTO lote_entregas (actor_id, cantidad, huella, sintetico, rol) VALUES (?, ?, ?, ?, ?) RETURNING id",
                actorId, entradas.size(), huella, sintetico, rol);
        jdbc.batchUpdate("""
                INSERT INTO entrega (lote_id, actor_id, tipo, divipola, municipio, zona, fecha, beneficiario)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""",
                filas.stream().map(f -> new Object[] {lote, actorId, f[0], f[1], f[2], f[3], f[4], f[5]}).toList());

        List<Long> alertas = cruzar(lote);
        movimientos.sellar(rol, "lote de entregas #%d | actor #%d | %d entregas | sha256 %s%s".formatted(
                lote, actorId, entradas.size(), huella,
                alertas.isEmpty() ? "" : " | ayuda_duplicada " + alertas.stream().map(a -> "#" + a).toList()));
        return new Lote(lote, actorId, actor, entradas.size(), huella, sintetico, null, true, true, alertasDe(lote));
    }

    /**
     * Mismo seudónimo y misma ayuda, de otro actor, a `ventanaDias` días o menos. Una alerta por
     * municipio y tipo de ayuda del lote; cuenta hogares y entregas, y nombra a los actores.
     */
    private List<Long> cruzar(long lote) {
        return jdbc.queryForList("""
                INSERT INTO alerta_ayuda (lote_id, divipola, municipio, tipo_ayuda, actores, beneficiarios, entregas, ventana_dias)
                SELECT ?, c.divipola, c.municipio, c.tipo,
                       ARRAY(SELECT a.nombre FROM actor a WHERE a.id = ANY (c.ids) ORDER BY a.nombre),
                       c.beneficiarios, c.entregas, ?
                FROM (SELECT e.divipola, min(e.municipio) AS municipio, e.tipo,
                             count(DISTINCT e.beneficiario) AS beneficiarios,
                             count(DISTINCT e.id) + count(DISTINCT o.id) AS entregas,
                             array_agg(DISTINCT e.actor_id) || array_agg(DISTINCT o.actor_id) AS ids
                      FROM entrega e
                      JOIN entrega o ON o.beneficiario = e.beneficiario AND o.tipo = e.tipo
                                    AND o.actor_id <> e.actor_id AND abs(o.fecha - e.fecha) <= ?
                      WHERE e.lote_id = ?
                      GROUP BY e.divipola, e.tipo) c
                ORDER BY c.divipola, c.tipo
                RETURNING id""", Long.class, lote, ventanaDias, ventanaDias, lote);
    }

    /** tipo, divipola, municipio, zona, fecha, beneficiario. El mensaje dice qué fila, nunca el seudónimo. */
    private Object[] validar(Entrada e, int fila) {
        if (e == null) {
            throw new IllegalArgumentException("la entrega %d viene vacía".formatted(fila));
        }
        try {
            if (e.tipo() == null || !Entregas.TIPOS.contains(e.tipo())) {
                throw new IllegalArgumentException("el tipo de ayuda debe ser uno de " + Entregas.TIPOS);
            }
            if (e.divipola() == null || !e.divipola().matches("^[0-9]{5}$")) {
                throw new IllegalArgumentException("el municipio va con su código DIVIPOLA de 5 dígitos");
            }
            String zona = zona(e.zona());
            Optional<String[]> conocida = jdbc.query(
                    "SELECT municipio, zona FROM zona_ayuda WHERE divipola = ? AND lower(zona) = lower(?)",
                    (rs, n) -> new String[] {rs.getString(1), rs.getString(2)}, e.divipola(), zona).stream().findFirst();
            String municipio = conocida.map(z -> z[0])
                    .or(() -> jdbc.query("SELECT municipio FROM zona_ayuda WHERE divipola = ? LIMIT 1",
                            (rs, n) -> rs.getString(1), e.divipola()).stream().findFirst())
                    .orElseGet(() -> Movimientos.texto(e.municipio(), "el nombre del municipio"));
            return new Object[] {e.tipo(), e.divipola(), municipio, conocida.map(z -> z[1]).orElse(zona),
                    Movimientos.pasada(e.fecha(), "la fecha de entrega"), Seudonimo.exigir(e.beneficiario())};
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("entrega %d: %s".formatted(fila, ex.getMessage()), ex);
        }
    }

    private static String zona(String valor) {
        if (valor == null || valor.isBlank()) {
            return "";
        }
        String limpia = valor.strip().replaceAll("\\s+", " ");
        if (limpia.length() > TEXTO_ZONA || limpia.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("la zona pasa de %d caracteres o trae caracteres no válidos".formatted(TEXTO_ZONA));
        }
        return limpia;
    }

    private static String linea(long actor, String tipo, String divipola, String zona, LocalDate fecha, String beneficiario) {
        return String.join("|", Long.toString(actor), tipo, divipola, zona, fecha.toString(), beneficiario) + "\n";
    }

    static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ─── zonas ───

    @Transactional
    public long crearZona(Zona z, String rol) {
        return crearZona(z, rol, false);
    }

    @Transactional
    public long crearZona(Zona z, String rol, boolean sintetica) {
        exigirRol(rol, "coordinador");
        if (z == null || z.divipola() == null || !z.divipola().matches("^[0-9]{5}$")) {
            throw new IllegalArgumentException("el municipio va con su código DIVIPOLA de 5 dígitos");
        }
        if (z.hogares() == null || z.hogares() < 0) {
            throw new IllegalArgumentException("faltan los hogares afectados (0 o más)");
        }
        if ((z.lat() == null) != (z.lon() == null)
                || z.lat() != null && (Math.abs(z.lat()) > 90 || Math.abs(z.lon()) > 180)) {
            throw new IllegalArgumentException("la ubicación necesita latitud y longitud válidas, o ninguna");
        }
        movimientos.bloquear();
        long id = movimientos.insertar("esa zona ya está registrada en ese municipio", """
                INSERT INTO zona_ayuda (divipola, municipio, zona, lat, lon, hogares, fuente, sintetica)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""",
                z.divipola(), Movimientos.texto(z.municipio(), "el nombre del municipio"), zona(z.zona()), z.lat(), z.lon(),
                z.hogares(), Movimientos.texto(z.fuente(), "la fuente de los hogares afectados"), sintetica);
        movimientos.sellar(rol, "zona de ayuda #%d | divipola %s | %d hogares afectados".formatted(id, z.divipola(), z.hogares()));
        return id;
    }

    public List<Zona> zonas() {
        return jdbc.query("SELECT * FROM zona_ayuda ORDER BY municipio, zona", (rs, n) -> new Zona(rs.getLong("id"),
                rs.getString("divipola"), rs.getString("municipio"), rs.getString("zona"), rs.getObject("lat", Double.class),
                rs.getObject("lon", Double.class), rs.getInt("hogares"), rs.getString("fuente"), rs.getBoolean("sintetica")));
    }

    // ─── consultas ───

    /**
     * Una fila por zona con hogares afectados, más las zonas donde se entregó sin dato de afectados.
     * `tipo` null = todas las ayudas juntas (más grueso: suma mercados con kits).
     */
    public List<Cobertura> cobertura(String tipo, Integer ventana) {
        if (tipo != null && !tipo.isBlank() && !Entregas.TIPOS.contains(tipo)) {
            throw new IllegalArgumentException("el tipo de ayuda debe ser uno de " + Entregas.TIPOS);
        }
        String filtro = tipo == null || tipo.isBlank() ? null : tipo;
        int dias = ventana == null ? ventanaDias : Math.clamp(ventana, 1, 365);
        return jdbc.query("""
                WITH e AS (SELECT * FROM entrega WHERE ?::text IS NULL OR tipo = ?::text),
                dup AS (SELECT DISTINCT e1.id FROM e e1
                        JOIN e e2 ON e2.beneficiario = e1.beneficiario AND e2.tipo = e1.tipo
                                 AND e2.actor_id <> e1.actor_id AND abs(e2.fecha - e1.fecha) <= ?),
                zonas AS (SELECT divipola, zona, municipio, lat, lon, hogares, sintetica FROM zona_ayuda
                          UNION ALL
                          SELECT DISTINCT ON (x.divipola, x.zona) x.divipola, x.zona, x.municipio,
                                 NULL::float8, NULL::float8, NULL::int, false
                          FROM e x
                          WHERE NOT EXISTS (SELECT 1 FROM zona_ayuda z WHERE z.divipola = x.divipola AND z.zona = x.zona))
                SELECT z.divipola, z.zona, z.municipio, z.lat, z.lon, z.hogares, z.sintetica,
                       count(e.id) AS entregas, count(DISTINCT e.beneficiario) AS atendidos,
                       count(DISTINCT e.beneficiario) FILTER (WHERE dup.id IS NOT NULL) AS duplicados
                FROM zonas z
                LEFT JOIN e ON e.divipola = z.divipola AND e.zona = z.zona
                LEFT JOIN dup ON dup.id = e.id
                GROUP BY z.divipola, z.zona, z.municipio, z.lat, z.lon, z.hogares, z.sintetica
                ORDER BY z.municipio, z.zona""", (rs, n) -> {
            Integer hogares = rs.getObject("hogares", Integer.class);
            long entregas = rs.getLong("entregas");
            return new Cobertura(rs.getString("divipola"), rs.getString("municipio"), rs.getString("zona"),
                    rs.getObject("lat", Double.class), rs.getObject("lon", Double.class), hogares, entregas,
                    rs.getLong("atendidos"), rs.getLong("duplicados"), Cobertura.indice(entregas, hogares),
                    Cobertura.clasificar(entregas, hogares), rs.getBoolean("sintetica"));
        }, filtro, filtro, dias);
    }

    public List<Alerta> alertas() {
        return jdbc.query("SELECT * FROM alerta_ayuda ORDER BY id DESC LIMIT 500", BeneficiariosService::alerta);
    }

    private List<Alerta> alertasDe(long lote) {
        return jdbc.query("SELECT * FROM alerta_ayuda WHERE lote_id = ? ORDER BY id", BeneficiariosService::alerta, lote);
    }

    public List<Registro> entregas(Integer limite) {
        int tope = limite == null ? 500 : Math.clamp(limite, 1, 2000);
        return jdbc.query("""
                SELECT e.id, e.lote_id, e.actor_id, a.nombre, e.tipo, e.divipola, e.municipio, e.zona, e.fecha
                FROM entrega e JOIN actor a ON a.id = e.actor_id ORDER BY e.id DESC LIMIT ?""",
                (rs, n) -> new Registro(rs.getLong(1), rs.getLong(2), rs.getLong(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), rs.getString(7), rs.getString(8), rs.getObject(9, LocalDate.class)), tope);
    }

    /**
     * Cada lote con dos comprobaciones: `integro` (su SHA-256 sigue saliendo de las entregas guardadas)
     * y `sellado` (hay un bloque de la cadena con ese SHA-256).
     */
    @Transactional(readOnly = true)
    public List<Lote> lotes() {
        Map<Long, StringBuilder> canonico = new java.util.HashMap<>();
        jdbc.query("SELECT lote_id, actor_id, tipo, divipola, zona, fecha, beneficiario FROM entrega ORDER BY id", rs -> {
            canonico.computeIfAbsent(rs.getLong(1), k -> new StringBuilder()).append(linea(rs.getLong(2), rs.getString(3),
                    rs.getString(4), rs.getString(5), rs.getObject(6, LocalDate.class), rs.getString(7)));
        });
        return jdbc.query("""
                SELECT l.*, a.nombre,
                       EXISTS (SELECT 1 FROM ledger_entries b
                               WHERE b.content LIKE 'lote de entregas #' || l.id || ' |%sha256 ' || l.huella || '%') AS sellado
                FROM lote_entregas l JOIN actor a ON a.id = l.actor_id ORDER BY l.id DESC LIMIT 500""", (rs, n) -> {
            long id = rs.getLong("id");
            StringBuilder lineas = canonico.get(id);
            String huella = rs.getString("huella");
            return new Lote(id, rs.getLong("actor_id"), rs.getString("nombre"), rs.getInt("cantidad"), huella,
                    rs.getBoolean("sintetico"), instante(rs.getObject("creado_en", OffsetDateTime.class)),
                    lineas != null && sha256(lineas.toString()).equals(huella), rs.getBoolean("sellado"), List.of());
        });
    }

    private static Alerta alerta(ResultSet rs, int n) throws SQLException {
        Array actores = rs.getArray("actores");
        return new Alerta(rs.getLong("id"), rs.getString("tipo"), rs.getLong("lote_id"), rs.getString("divipola"),
                rs.getString("municipio"), rs.getString("tipo_ayuda"), Arrays.asList((String[]) actores.getArray()),
                rs.getInt("beneficiarios"), rs.getInt("entregas"), rs.getInt("ventana_dias"), rs.getString("estado"),
                instante(rs.getObject("creada_en", OffsetDateTime.class)));
    }

    private static Instant instante(OffsetDateTime fecha) {
        return fecha == null ? null : fecha.toInstant();
    }

    static void exigirRol(String rol, String... permitidos) {
        if (rol == null || !List.of("coordinador", "ordenador", "supervisor", "tesorero").contains(rol)) {
            throw new IllegalArgumentException("el rol debe ser coordinador, ordenador, supervisor o tesorero");
        }
        if (!List.of(permitidos).contains(rol)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "eso lo hace el rol %s y estás como %s"
                    .formatted(String.join(" o ", permitidos), rol));
        }
    }
}
