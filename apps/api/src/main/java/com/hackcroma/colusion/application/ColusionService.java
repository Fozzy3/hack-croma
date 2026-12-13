package com.hackcroma.colusion.application;

import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.colusion.domain.Cotizacion;
import com.hackcroma.shared.Movimientos;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Guarda cada comparación de cotizaciones y la sella en la cadena: así sobrevive a una recarga y
 * queda en la auditoría. La decisión de retener el contrato la toma {@code CupoService}.
 */
@Service
public class ColusionService {

    private static final java.util.Map<String, String> SENALES = java.util.Map.of("misma_direccion", "misma dirección",
            "texto_copiado", "texto copiado", "precios_calcados", "precios calcados",
            "mismo_representante", "mismo representante legal", "red_vinculada", "vinculadas en el registro");

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final ObjectMapper json;
    private final RedService red;

    public ColusionService(JdbcTemplate jdbc, Movimientos movimientos, ObjectMapper json, RedService red) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.json = json;
        this.red = red;
    }

    /** Compara sin guardar, con la quinta señal: si las empresas están vinculadas en el registro (red de proveedores). */
    public Colusion analizar(List<Cotizacion> cotizaciones) {
        if (cotizaciones == null) {
            throw new IllegalArgumentException("faltan las cotizaciones");
        }
        return Colusion.analizar(cotizaciones, red.vinculos(cotizaciones));
    }

    /** Solo datos de empresa: el representante legal no sale de aquí. */
    public record Empresa(String nit, String razonSocial) {
    }

    /** Lo guardado. `nivel` y `senales` son los mismos de {@link Colusion}; `huella` es la que va en la cadena. */
    public record Comparacion(long id, Long asignacionId, String nivel, List<Colusion.Senal> senales,
                              List<Empresa> proveedores, String huella, Instant creadaEn) {
    }

    /** Compara, guarda y sella. Sin contrato: la comparación hecha desde la pantalla de colusión. */
    @Transactional
    public Comparacion comparar(List<Cotizacion> cotizaciones, String rol) {
        Colusion resultado = analizar(cotizaciones);
        movimientos.bloquear();
        return registrar(cotizaciones, resultado, null, rol);
    }

    /** Se llama dentro de la transacción de quien asigna, con el candado ya tomado. */
    @Transactional
    public Comparacion registrar(List<Cotizacion> cotizaciones, Colusion resultado, Long asignacionId, String rol) {
        List<Empresa> empresas = cotizaciones.stream().map(c -> new Empresa(c.nit().strip(), c.razonSocial().strip())).toList();
        String proveedores = json.writeValueAsString(empresas);
        String senales = json.writeValueAsString(resultado.senales());
        String huella = sha256(resultado.nivel() + "\n" + proveedores + "\n" + senales);
        long id = movimientos.insertar(null, """
                INSERT INTO comparacion_colusion (asignacion_id, nivel, proveedores, senales, huella, rol)
                VALUES (?, ?, ?::jsonb, ?::jsonb, ?, ?) RETURNING id""",
                asignacionId, resultado.nivel(), proveedores, senales, huella, Movimientos.texto(rol, "el rol"));
        movimientos.sellar(rol, "colusión #%d %s | %s | %d cotizaciones | %d señales | evidencia sha256 %s".formatted(id,
                resultado.nivel(), asignacionId == null ? "sin contrato" : "asignación #" + asignacionId,
                cotizaciones.size(), resultado.senales().size(), huella));
        return buscar(id).orElseThrow();
    }

    /** Para la alerta: nivel y, por cada par, sus señales en una frase. */
    public static String resumen(Comparacion c) {
        String pares = c.senales().stream().collect(Collectors.groupingBy(s -> String.join(" y ", s.proveedores()),
                        java.util.LinkedHashMap::new, Collectors.mapping(s -> SENALES.getOrDefault(s.tipo(), s.tipo()),
                                Collectors.joining(", "))))
                .entrySet().stream().map(e -> e.getKey() + ": " + e.getValue())
                .collect(Collectors.joining("; "));
        return "Cotizaciones en %s (comparación #%d). %s.".formatted(c.nivel(), c.id(), pares);
    }

    public List<Comparacion> listar() {
        return jdbc.query("SELECT * FROM comparacion_colusion ORDER BY id DESC LIMIT 100", this::mapear);
    }

    public Optional<Comparacion> deAsignacion(long asignacionId) {
        return jdbc.query("SELECT * FROM comparacion_colusion WHERE asignacion_id = ? ORDER BY id DESC LIMIT 1",
                this::mapear, asignacionId).stream().findFirst();
    }

    private Optional<Comparacion> buscar(long id) {
        return jdbc.query("SELECT * FROM comparacion_colusion WHERE id = ?", this::mapear, id).stream().findFirst();
    }

    private Comparacion mapear(java.sql.ResultSet rs, int fila) throws java.sql.SQLException {
        return new Comparacion(rs.getLong("id"), rs.getObject("asignacion_id", Long.class), rs.getString("nivel"),
                json.readValue(rs.getString("senales"), new TypeReference<List<Colusion.Senal>>() { }),
                json.readValue(rs.getString("proveedores"), new TypeReference<List<Empresa>>() { }),
                rs.getString("huella"), rs.getObject("creada_en", OffsetDateTime.class).toInstant());
    }

    private static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
