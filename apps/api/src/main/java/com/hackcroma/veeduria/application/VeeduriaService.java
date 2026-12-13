package com.hackcroma.veeduria.application;

import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.reputacion.application.ReputacionService;
import com.hackcroma.shared.Movimientos;
import com.hackcroma.veeduria.VeeduriaModule;
import com.hackcroma.veeduria.domain.Saneador;
import com.hackcroma.veeduria.domain.TipoReporte;
import com.hackcroma.veeduria.domain.Ubicacion;
import com.hackcroma.veeduria.infrastructure.persistence.Municipios;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

/**
 * Un ciudadano cuenta qué pasó en su vereda y dónde; esto lo vuelve una alerta sobre los contratos de su
 * municipio. Es un reporte <b>sin verificar</b>: no bloquea pagos ni acusa a nadie, pone a mirar.
 *
 * <ul>
 *   <li>Una alerta por municipio y tipo cada 24 horas; los reportes siguientes suben el contador.</li>
 *   <li>Quien reporta queda como HMAC del canal y el chat: sirve para el límite por persona y para contar
 *   vecinos distintos, y no deja recuperar el ID ni el teléfono.</li>
 *   <li>La ubicación se guarda redondeada a ~1 km; el punto exacto solo se usa en memoria para el municipio.</li>
 *   <li>La huella del reporte se sella en la cadena, para que no se pueda borrar o cambiar callado.</li>
 * </ul>
 */
@Service
@VeeduriaModule
public class VeeduriaService {

    private static final Logger log = LoggerFactory.getLogger(VeeduriaService.class);
    private static final Set<String> CANALES = Set.of("telegram", "whatsapp", "web", "otro");
    private static final HexFormat HEX = HexFormat.of();
    private static final int PRINCIPALES = 3;

    private final JdbcTemplate jdbc;
    private final Municipios municipios;
    private final LedgerService ledger;
    private final Movimientos movimientos;
    private final ObjectProvider<AnalisisService> analisis;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    private final byte[] secreto;
    private final int limitePorHora;

    /** El reporte baja un poco la reputación de los proveedores del municipio. */
    @org.springframework.beans.factory.annotation.Autowired
    private ReputacionService reputacion;

    /** Radar ciudadano (QR por entrega). Opcional: el módulo se puede apagar. */
    @org.springframework.beans.factory.annotation.Autowired
    private ObjectProvider<com.hackcroma.radar.application.RadarService> radar;

    public VeeduriaService(JdbcTemplate jdbc, Municipios municipios, LedgerService ledger, Movimientos movimientos,
                           ObjectProvider<AnalisisService> analisis, ObjectMapper json, PlatformTransactionManager transacciones,
                           @Value("${veeduria.secreto:}") String secreto, @Value("${veeduria.token:}") String token,
                           @Value("${veeduria.limite-por-hora:5}") int limitePorHora) {
        this.jdbc = jdbc;
        this.municipios = municipios;
        this.ledger = ledger;
        this.movimientos = movimientos;
        this.analisis = analisis;
        this.json = json;
        this.tx = new TransactionTemplate(transacciones);
        // Sin secreto propio, el del bot. Sin ninguno, el endpoint ya responde 503 antes de llegar aquí.
        String llave = secreto == null || secreto.isBlank() ? (token == null ? "" : token.strip()) : secreto.strip();
        this.secreto = llave.getBytes(StandardCharsets.UTF_8);
        this.limitePorHora = limitePorHora;
    }

    public record Pedido(String texto, Double lat, Double lon, String municipio, String canal, String reportante) {
    }

    public record Recibo(String ticket, long reporte, long alerta, String tipo, String tipoNombre, String municipio,
                         String departamento, String resolucion, int reportes, int vecinos, int contratos, long valor,
                         boolean nueva, String huella, String aviso) {
    }

    public Recibo reportar(Pedido p) {
        if (secreto.length == 0) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "los reportes ciudadanos no están disponibles en este momento");
        }
        String texto = Saneador.limpiar(p.texto());
        if (texto.length() < 3) {
            throw new IllegalArgumentException("cuéntanos en pocas palabras qué pasó");
        }
        String canal = p.canal() == null || p.canal().isBlank() ? "otro" : p.canal().strip().toLowerCase();
        if (!CANALES.contains(canal)) {
            throw new IllegalArgumentException("el canal debe ser telegram, whatsapp, web u otro");
        }
        if (p.reportante() == null || p.reportante().isBlank() || p.reportante().length() > 200) {
            throw new IllegalArgumentException("falta quién reporta (el bot manda el canal y el chat)");
        }
        String reportante = hmac(canal + ":" + p.reportante().strip());
        if ((p.lat() == null) != (p.lon() == null)) {
            throw new IllegalArgumentException("la ubicación necesita latitud y longitud");
        }
        // Fuera de la transacción: si PostGIS falla, Postgres abortaría la transacción entera.
        Ubicacion donde = (p.lat() != null ? municipios.porPunto(p.lat(), p.lon()) : municipios.porNombre(p.municipio()))
                .orElseThrow(() -> new IllegalArgumentException(p.lat() != null
                        ? "esa ubicación no cae en ningún municipio de Colombia que conozcamos"
                        : "no encontramos ese municipio; escribe «municipio, departamento» o comparte la ubicación"));
        TipoReporte tipo = TipoReporte.clasificar(texto);
        Contratos contratos = contratos(donde);
        Double lat = Saneador.redondear(p.lat());
        Double lon = Saneador.redondear(p.lon());
        return tx.execute(estado -> guardar(texto, canal, reportante, donde, tipo, contratos, lat, lon));
    }

    private Recibo guardar(String texto, String canal, String reportante, Ubicacion donde, TipoReporte tipo,
                           Contratos contratos, Double lat, Double lon) {
        // El mismo candado que los movimientos del dinero: el bloque guarda la huella del estado sin carreras.
        movimientos.bloquear();
        Integer recientes = jdbc.queryForObject("""
                SELECT count(*) FROM veeduria_reporte WHERE reportante = ? AND creado_en > now() - interval '1 hour'""",
                Integer.class, reportante);
        if (recientes != null && recientes >= limitePorHora) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "ya recibimos %d reportes tuyos en la última hora; intenta más tarde".formatted(limitePorHora));
        }
        String principales = json.writeValueAsString(contratos.principales());
        Long existente = jdbc.query("""
                        SELECT id FROM veeduria_alerta
                        WHERE municipio = ? AND departamento = ? AND tipo = ? AND estado = 'abierta'
                          AND abierta_en > now() - interval '24 hours'
                        ORDER BY id DESC LIMIT 1""",
                (rs, n) -> rs.getLong(1), donde.municipio(), donde.departamento(), tipo.codigo()).stream().findFirst().orElse(null);
        long alerta;
        if (existente != null) {
            alerta = existente;
            jdbc.update("""
                    UPDATE veeduria_alerta SET reportes = reportes + 1, ultimo_en = now(), contratos = ?, valor = ?,
                           principales = ?::jsonb WHERE id = ?""", contratos.cuantos(), contratos.valor(), principales, alerta);
        } else {
            alerta = jdbc.queryForObject("""
                            INSERT INTO veeduria_alerta (municipio, departamento, tipo, contratos, valor, principales, lat, lon)
                            VALUES (?, ?, ?, ?, ?, ?::jsonb, ?, ?) RETURNING id""", Long.class,
                    donde.municipio(), donde.departamento(), tipo.codigo(), contratos.cuantos(), contratos.valor(), principales,
                    Saneador.redondear(donde.lat()), Saneador.redondear(donde.lon()));
        }
        Instant ahora = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String huella = sha256(String.join("|", "veeduria", String.valueOf(alerta), tipo.codigo(), donde.nombre(),
                String.valueOf(lat), String.valueOf(lon), canal, texto, reportante, ahora.toString()));
        long reporte = jdbc.queryForObject("""
                        INSERT INTO veeduria_reporte (alerta_id, tipo, texto, canal, resolucion, lat, lon, reportante, huella, creado_en)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""", Long.class,
                alerta, tipo.codigo(), texto, canal, donde.resolucion(), lat, lon, reportante, huella, Timestamp.from(ahora));
        // Sin texto ni reportante en la cadena: los bloques no se borran (docs/legal.md).
        ledger.append("veeduria reporte #%d | alerta ciudadana #%d %s | %s | huella %s | estado %s"
                .formatted(reporte, alerta, tipo.codigo(), donde.nombre(), huella, movimientos.huella()));
        String municipio = TipoReporte.normalizar(donde.municipio());
        String depto = TipoReporte.normalizar(donde.departamento());
        reputacion.alReporteCiudadano(reporte, tipo.codigo(), m -> mismoMunicipio(m, municipio, depto));
        if (tipo.codigo().equals("no_llego")) {
            // Radar ciudadano: con suficientes «no llegó» sobre una entrega con recibido, alerta entrega_fantasma (F10).
            radar.ifAvailable(r -> r.evaluar(null, donde.municipio(), donde.departamento()));
        }
        Map<String, Object> cuenta = jdbc.queryForMap("""
                SELECT a.reportes, count(DISTINCT r.reportante) AS vecinos
                FROM veeduria_alerta a JOIN veeduria_reporte r ON r.alerta_id = a.id
                WHERE a.id = ? GROUP BY a.reportes""", alerta);
        int reportes = ((Number) cuenta.get("reportes")).intValue();
        int vecinos = ((Number) cuenta.get("vecinos")).intValue();
        log.info("veeduria reporte={} alerta={} tipo={} resolucion={} nueva={}", reporte, alerta, tipo.codigo(),
                donde.resolucion(), existente == null);
        return new Recibo(ticket(reporte), reporte, alerta, tipo.codigo(), tipo.nombre, donde.municipio(), donde.departamento(),
                donde.resolucion(), reportes, vecinos, contratos.cuantos(), contratos.valor(), existente == null, huella,
                "Reporte ciudadano, sin verificar: abre una revisión, no es una acusación.");
    }

    /** Alertas ciudadanas, de la más reciente a la más vieja, con los tres últimos textos (ya saneados). */
    public List<Map<String, Object>> alertas() {
        List<Map<String, Object>> filas = jdbc.queryForList("""
                SELECT a.id, a.municipio, a.departamento, a.tipo, a.reportes, a.contratos, a.valor, a.principales::text AS principales,
                       a.lat, a.lon, a.estado, a.abierta_en, a.ultimo_en,
                       (SELECT count(DISTINCT r.reportante) FROM veeduria_reporte r WHERE r.alerta_id = a.id) AS vecinos,
                       (SELECT json_agg(m.texto)::text FROM (SELECT texto FROM veeduria_reporte r WHERE r.alerta_id = a.id
                                                             ORDER BY r.id DESC LIMIT 3) m) AS muestras
                FROM veeduria_alerta a ORDER BY a.ultimo_en DESC, a.id DESC LIMIT 500""");
        List<Map<String, Object>> salida = new ArrayList<>(filas.size());
        for (Map<String, Object> f : filas) {
            Map<String, Object> a = new LinkedHashMap<>();
            a.put("id", f.get("id"));
            a.put("tipo", f.get("tipo"));
            a.put("tipoNombre", TipoReporte.deCodigo((String) f.get("tipo")).nombre);
            a.put("municipio", f.get("municipio"));
            a.put("departamento", f.get("departamento"));
            a.put("lat", numero(f.get("lat")));
            a.put("lon", numero(f.get("lon")));
            a.put("reportes", f.get("reportes"));
            a.put("vecinos", ((Number) f.get("vecinos")).intValue());
            a.put("contratos", f.get("contratos"));
            a.put("valor", f.get("valor"));
            a.put("principales", json.readTree((String) f.get("principales")));
            a.put("muestras", f.get("muestras") == null ? List.of() : json.readTree((String) f.get("muestras")));
            a.put("estado", f.get("estado"));
            a.put("abiertaEn", instante(f.get("abierta_en")));
            a.put("ultimoEn", instante(f.get("ultimo_en")));
            a.put("verificado", false);
            salida.add(a);
        }
        return salida;
    }

    /** Para el mapa: cuántos reportes y vecinos por municipio, y de qué tipo. */
    public List<Map<String, Object>> porMunicipio() {
        return jdbc.query("""
                SELECT a.municipio, a.departamento, max(a.lat) AS lat, max(a.lon) AS lon, sum(a.reportes) AS reportes,
                       max(a.ultimo_en) AS ultimo,
                       (SELECT count(DISTINCT r.reportante) FROM veeduria_reporte r JOIN veeduria_alerta b ON b.id = r.alerta_id
                        WHERE b.municipio = a.municipio AND b.departamento = a.departamento) AS vecinos,
                       (SELECT json_object_agg(t.tipo, t.n) FROM (
                            SELECT c.tipo, sum(c.reportes) AS n FROM veeduria_alerta c
                            WHERE c.municipio = a.municipio AND c.departamento = a.departamento GROUP BY c.tipo) t)::text AS tipos
                FROM veeduria_alerta a
                GROUP BY a.municipio, a.departamento ORDER BY sum(a.reportes) DESC""", (rs, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("municipio", rs.getString("municipio"));
            m.put("departamento", rs.getString("departamento"));
            m.put("lat", numero(rs.getBigDecimal("lat")));
            m.put("lon", numero(rs.getBigDecimal("lon")));
            m.put("reportes", rs.getLong("reportes"));
            m.put("vecinos", rs.getLong("vecinos"));
            m.put("tipos", json.readTree(rs.getString("tipos")));
            m.put("ultimo", instante(rs.getObject("ultimo", OffsetDateTime.class)));
            m.put("verificado", false);
            return m;
        });
    }

    // ─── contratos del municipio ───

    record Contratos(int cuantos, long valor, List<Map<String, Object>> principales) {
    }

    /**
     * Asignaciones de la plataforma en el municipio (aceptadas o en revisión) y, si el warehouse responde,
     * los contratos del sismo en SECOP. Lo de SECOP es solo contexto: no suma al conteo.
     */
    Contratos contratos(Ubicacion donde) {
        String municipio = TipoReporte.normalizar(donde.municipio());
        String depto = TipoReporte.normalizar(donde.departamento());
        List<Map<String, Object>> propias = jdbc.queryForList("""
                SELECT id, item, proveedor, valor, municipio FROM asignacion WHERE estado IN ('aceptada', 'revision')""")
                .stream().filter(a -> mismoMunicipio((String) a.get("municipio"), municipio, depto)).toList();
        long valor = propias.stream().mapToLong(a -> ((Number) a.get("valor")).longValue()).sum();
        List<Map<String, Object>> principales = new ArrayList<>();
        propias.stream().sorted(Comparator.comparingLong((Map<String, Object> a) -> ((Number) a.get("valor")).longValue()).reversed())
                .limit(PRINCIPALES)
                .forEach(a -> principales.add(contrato("plataforma", "asignacion #" + a.get("id"), a.get("item"), a.get("proveedor"),
                        ((Number) a.get("valor")).longValue())));
        if (principales.size() < PRINCIPALES) {
            principales.addAll(secop(municipio, depto, PRINCIPALES - principales.size()));
        }
        return new Contratos(propias.size(), valor, principales);
    }

    private List<Map<String, Object>> secop(String municipio, String depto, int cuantos) {
        AnalisisService a = analisis.getIfAvailable();
        if (a == null) {
            return List.of();
        }
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> lista = (List<Map<String, Object>>) a.sismo(null, 200, 0).get("contratos");
            return lista.stream()
                    .filter(c -> municipio.equals(TipoReporte.normalizar((String) c.get("municipio")))
                            && (depto.isEmpty() || depto.equals(TipoReporte.normalizar((String) c.get("departamento")))))
                    .limit(cuantos)
                    .map(c -> contrato("secop", String.valueOf(c.get("id_contrato")), c.get("objeto"), c.get("proveedor"),
                            c.get("valor") instanceof Number n ? n.longValue() : 0))
                    .toList();
        } catch (RuntimeException e) {
            // Sin warehouse (503) o caído: la alerta se abre igual, con lo de la plataforma.
            log.info("veeduria sin contratos de SECOP fallo={}", e.getClass().getSimpleName());
            return List.of();
        }
    }

    /** «Pereira, Risaralda» o «Pereira»: el nombre igual y, si la asignación lo dice, el mismo departamento. */
    public static boolean mismoMunicipio(String texto, String municipio, String depto) {
        if (texto == null) {
            return false;
        }
        String[] partes = texto.split(",", 2);
        if (!TipoReporte.normalizar(partes[0]).equals(municipio)) {
            return false;
        }
        return partes.length == 1 || depto.isEmpty() || TipoReporte.normalizar(partes[1]).equals(depto);
    }

    private static Map<String, Object> contrato(String fuente, String id, Object objeto, Object proveedor, long valor) {
        Map<String, Object> c = new LinkedHashMap<>();
        c.put("fuente", fuente);
        c.put("id", id);
        c.put("objeto", objeto == null ? "" : objeto.toString());
        c.put("proveedor", proveedor == null ? "" : proveedor.toString());
        c.put("valor", valor);
        return c;
    }

    // ─── utilidades ───

    public static String ticket(long reporte) {
        return "VC-%06d".formatted(reporte);
    }

    String hmac(String valor) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto, "HmacSHA256"));
            return HEX.formatHex(mac.doFinal(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("no hay HmacSHA256 en esta JVM", e);
        }
    }

    private static String sha256(String texto) {
        try {
            return HEX.formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("no hay SHA-256 en esta JVM", e);
        }
    }

    private static Double numero(Object valor) {
        return valor instanceof BigDecimal b ? b.doubleValue() : valor instanceof Number n ? n.doubleValue() : null;
    }

    private static Instant instante(Object fecha) {
        return switch (fecha) {
            case OffsetDateTime o -> o.toInstant();
            case Timestamp t -> t.toInstant();
            case null, default -> null;
        };
    }
}
