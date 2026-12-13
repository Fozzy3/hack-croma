package com.hackcroma.radar.application;

import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.radar.RadarModule;
import com.hackcroma.radar.domain.Foto;
import com.hackcroma.radar.domain.TokenQr;
import com.hackcroma.shared.KAnonimato;
import com.hackcroma.shared.Movimientos;
import com.hackcroma.veeduria.application.VeeduriaService;
import com.hackcroma.veeduria.domain.TipoReporte;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

/**
 * Radar ciudadano contra entregas fantasma (docs/radar-ciudadano.md).
 *
 * <ol>
 *   <li>Cada asignación aceptada tiene un QR opaco ({@link TokenQr}) que se imprime en la orden de entrega.</li>
 *   <li>La comunidad lo escanea (web o Telegram) y dice si llegó, no llegó o llegó incompleto, con una foto
 *   opcional que se limpia de EXIF y GPS ({@link Foto}). Cada respuesta se sella en la cadena, solo su huella.</li>
 *   <li>Si {@code umbral} personas distintas dicen «no llegó» (por el QR o por la veeduría del municipio) sobre una
 *   entrega cuya factura tiene recibido, se abre la alerta roja {@code entrega_fantasma} sobre esa factura. La regla
 *   F10 de FacturaService retiene el pago de esa factura, y la alerta va primero en la bandeja del supervisor.</li>
 * </ol>
 *
 * Quien responde queda como HMAC con la misma llave y la misma forma de la veeduría ({@code canal:huella}): la misma
 * persona de Telegram que reporta por los dos lados cuenta una vez. Por la web es el HMAC de la IP: varias personas
 * detrás de la misma red cuentan como una (se queda corto, nunca se infla).
 */
@Service
@RadarModule
public class RadarService {

    private static final Logger log = LoggerFactory.getLogger(RadarService.class);
    private static final HexFormat HEX = HexFormat.of();
    public static final Set<String> RESPUESTAS = Set.of("llego", "no_llego", "incompleto");
    public static final String TIPO_ALERTA = "entrega_fantasma";
    static final String AVISO = "Respuesta ciudadana, sin verificar: si varias personas dicen que no llegó, un supervisor lo mira "
            + "antes de que se pague. No es una acusación.";

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final LedgerService ledger;
    private final TransactionTemplate tx;
    private final byte[] secreto;
    private final int umbral;
    private final String webUrl;
    private final String bot;
    private final int limitePorHora;
    private final int limiteQrPorHora;
    private final int limiteIpPorMinuto;
    private final Map<String, Integer> porIp = new HashMap<>();
    private long inicioMinuto = System.nanoTime();

    public RadarService(JdbcTemplate jdbc, Movimientos movimientos, LedgerService ledger, PlatformTransactionManager transacciones,
                        @Value("${veeduria.secreto:}") String secreto, @Value("${veeduria.token:}") String token,
                        @Value("${radar.umbral:3}") int umbral, @Value("${radar.web-url:http://localhost:4200}") String webUrl,
                        @Value("${radar.telegram-bot:}") String bot, @Value("${radar.limite-por-hora:10}") int limitePorHora,
                        @Value("${radar.limite-qr-por-hora:200}") int limiteQrPorHora,
                        @Value("${radar.limite-ip-por-minuto:30}") int limiteIpPorMinuto) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.ledger = ledger;
        this.tx = new TransactionTemplate(transacciones);
        // La misma llave de la veeduría: el HMAC de quien responde por Telegram coincide con el de quien reporta.
        String llave = secreto == null || secreto.isBlank() ? (token == null ? "" : token.strip()) : secreto.strip();
        this.secreto = llave.getBytes(StandardCharsets.UTF_8);
        this.umbral = Math.max(1, umbral);
        this.webUrl = webUrl == null ? "" : webUrl.strip().replaceAll("/+$", "");
        this.bot = bot == null ? "" : bot.strip().replaceFirst("^@", "");
        this.limitePorHora = limitePorHora;
        this.limiteQrPorHora = limiteQrPorHora;
        this.limiteIpPorMinuto = limiteIpPorMinuto;
    }

    // ─── QR de la orden de entrega ───

    /** Para imprimir: el token va en los enlaces, así que esto solo lo pide un funcionario. */
    public record Enlaces(long asignacionId, String web, String telegram, String png, String svg, Instant emitido) {
    }

    /** El QR de la asignación; lo crea la primera vez. Solo asignaciones aceptadas. */
    public Enlaces enlaces(long asignacionId) {
        exigirSecreto();
        return tx.execute(e -> {
            Boolean aceptada = jdbc.query("SELECT estado = 'aceptada' FROM asignacion WHERE id = ?",
                    (rs, n) -> rs.getBoolean(1), asignacionId).stream().findFirst().orElse(null);
            if (aceptada == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "no existe la asignación " + asignacionId);
            }
            Map<String, Object> qr = qr(asignacionId).orElse(null);
            if (qr == null) {
                if (!aceptada) {
                    throw new IllegalArgumentException("solo las asignaciones aceptadas tienen QR de entrega");
                }
                String semilla = TokenQr.semilla();
                jdbc.update("""
                        INSERT INTO entrega_qr (asignacion_id, semilla, token_sha256) VALUES (?, ?, ?)
                        ON CONFLICT (asignacion_id) DO NOTHING""", asignacionId, semilla,
                        TokenQr.sha256(TokenQr.derivar(secreto, semilla)));
                qr = qr(asignacionId).orElseThrow();
            }
            return enlacesDe(asignacionId, qr);
        });
    }

    /** Un QR nuevo: el viejo deja de servir (se perdió, se fotografió en un grupo, se filtró). Las respuestas quedan. */
    public Enlaces rotar(long asignacionId, String rol) {
        exigirSecreto();
        return tx.execute(e -> {
            movimientos.bloquear();
            if (qr(asignacionId).isEmpty()) {
                throw new IllegalArgumentException("esa asignación todavía no tiene QR");
            }
            String semilla = TokenQr.semilla();
            jdbc.update("UPDATE entrega_qr SET semilla = ?, token_sha256 = ?, rotado_en = now() WHERE asignacion_id = ?",
                    semilla, TokenQr.sha256(TokenQr.derivar(secreto, semilla)), asignacionId);
            movimientos.sellar(rol, "radar QR rotado | asignación #%d".formatted(asignacionId));
            return enlacesDe(asignacionId, qr(asignacionId).orElseThrow());
        });
    }

    private Optional<Map<String, Object>> qr(long asignacionId) {
        return jdbc.queryForList("SELECT id, semilla, emitido_en, rotado_en FROM entrega_qr WHERE asignacion_id = ?", asignacionId)
                .stream().findFirst();
    }

    private Enlaces enlacesDe(long asignacionId, Map<String, Object> qr) {
        String token = TokenQr.derivar(secreto, ((String) qr.get("semilla")).strip());
        Object cuando = qr.get("rotado_en") != null ? qr.get("rotado_en") : qr.get("emitido_en");
        return new Enlaces(asignacionId, webUrl + "/confirmar/" + token, telegram(token),
                "/entregas/qr/%d.png".formatted(asignacionId), "/entregas/qr/%d.svg".formatted(asignacionId), instante(cuando));
    }

    private String telegram(String token) {
        return bot.isEmpty() ? null : "https://t.me/%s?start=%s".formatted(bot, token);
    }

    // ─── Lo que ve la comunidad ───

    /** Lo mínimo para que la comunidad sepa de qué entrega le preguntan. Sin ids, sin proveedor, sin valores. */
    public record Entrega(String item, String unidad, long cantidad, String municipio, List<String> respuestas,
                          String telegram, String aviso) {
    }

    public Entrega leer(String token, String ip) {
        limitarIp(ip);
        String t = TokenQr.normalizar(token);
        Map<String, Object> a = asignacionDe(t).orElseThrow(RadarService::noExiste);
        return new Entrega((String) a.get("item"), (String) a.get("unidad"), ((Number) a.get("cantidad")).longValue(),
                (String) a.get("municipio"), List.of("llego", "no_llego", "incompleto"), telegram(t), AVISO);
    }

    public record Recibo(String ticket, String respuesta, boolean foto, String huella, String aviso) {
    }

    /**
     * Una respuesta de la comunidad. `canal` es telegram (lo llama el bot con su token) o web. `identidad` es la
     * huella del chat que manda el bot, o la IP en la web: aquí se vuelve HMAC y no se guarda tal cual.
     */
    public Recibo responder(String token, String respuesta, String canal, String identidad, byte[] foto, String ip) {
        limitarIp(ip);
        exigirSecreto();
        String r = respuesta == null ? "" : respuesta.strip().toLowerCase(java.util.Locale.ROOT);
        if (!RESPUESTAS.contains(r)) {
            throw new IllegalArgumentException("la respuesta es llego, no_llego o incompleto");
        }
        if (!"telegram".equals(canal) && !"web".equals(canal)) {
            throw new IllegalArgumentException("el canal es telegram o web");
        }
        if (identidad == null || identidad.isBlank() || identidad.length() > 200) {
            throw new IllegalArgumentException("falta quién responde");
        }
        String t = TokenQr.normalizar(token);
        if (t == null) {
            throw noExiste();
        }
        String respondente = hmac(canal + ":" + identidad.strip());
        // Fuera de la transacción: decodificar y re-codificar es lo más pesado y no necesita el candado.
        Foto.Limpia limpia = foto == null ? null : Foto.limpiar(foto);
        return tx.execute(e -> guardar(t, r, canal, respondente, limpia));
    }

    private Recibo guardar(String token, String respuesta, String canal, String respondente, Foto.Limpia foto) {
        movimientos.bloquear();
        Map<String, Object> qr = jdbc.queryForList("SELECT id, asignacion_id FROM entrega_qr WHERE token_sha256 = ?",
                TokenQr.sha256(token)).stream().findFirst().orElseThrow(RadarService::noExiste);
        long qrId = ((Number) qr.get("id")).longValue();
        long asignacion = ((Number) qr.get("asignacion_id")).longValue();
        Integer mias = jdbc.queryForObject("""
                SELECT count(*) FROM entrega_confirmacion WHERE respondente = ? AND creada_en > now() - interval '1 hour'""",
                Integer.class, respondente);
        if (mias != null && mias >= limitePorHora) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "ya recibimos varias respuestas tuyas; intenta más tarde");
        }
        Integer delQr = jdbc.queryForObject("""
                SELECT count(*) FROM entrega_confirmacion WHERE qr_id = ? AND creada_en > now() - interval '1 hour'""",
                Integer.class, qrId);
        if (delQr != null && delQr >= limiteQrPorHora) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "esta entrega recibió muchas respuestas; intenta más tarde");
        }
        Long fotoId = foto == null ? null : jdbc.queryForObject("""
                INSERT INTO entrega_foto (tipo, ancho, alto, bytes, sha256) VALUES (?, ?, ?, ?, ?) RETURNING id""", Long.class,
                foto.tipo(), foto.ancho(), foto.alto(), foto.bytes(), foto.sha256());
        Instant ahora = Instant.now().truncatedTo(ChronoUnit.MICROS);
        String huella = sha256(String.join("|", "radar", String.valueOf(asignacion), respuesta, canal, respondente,
                foto == null ? "" : foto.sha256(), ahora.toString()));
        long id;
        try {
            id = jdbc.queryForObject("""
                    INSERT INTO entrega_confirmacion (asignacion_id, qr_id, respuesta, canal, respondente, foto_id, huella, creada_en)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""", Long.class,
                    asignacion, qrId, respuesta, canal, respondente, fotoId, huella, Timestamp.from(ahora));
        } catch (DuplicateKeyException ya) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "ya respondiste por esta entrega; gracias");
        }
        // Solo la huella: ni quién, ni la respuesta, ni la entrega. Los bloques no se borran (docs/legal.md).
        ledger.append("radar respuesta #%d | huella %s | estado %s".formatted(id, huella, movimientos.huella()));
        if (respuesta.equals("no_llego")) {
            evaluar(asignacion, null, null);
        }
        log.info("radar respuesta={} canal={} foto={}", id, canal, foto != null);
        return new Recibo(ticket(id), respuesta, foto != null, huella, AVISO);
    }

    public static String ticket(long id) {
        return "RC-%06d".formatted(id);
    }

    // ─── Detección de entregas fantasma ───

    /**
     * Revisa las facturas con recibido de una asignación, o de las asignaciones de un municipio, y abre la alerta
     * {@code entrega_fantasma} donde {@code umbral} personas distintas dicen «no llegó». Se llama dentro de la
     * transacción y con el candado de quien la llama. Devuelve las alertas que abrió.
     *
     * Cuenta: respuestas «no llegó» del QR de esa asignación, y reportes de la veeduría tipo no_llego del mismo
     * municipio desde que se creó la asignación. Sin polígonos: el municipio de la veeduría ya viene resuelto (centro
     * DIVIPOLA más cercano, hasta 35 km) y aquí se compara por nombre, con el departamento si ambos lo traen.
     */
    public List<Long> evaluar(Long asignacionId, String municipio, String departamento) {
        String mun = municipio == null ? null : TipoReporte.normalizar(municipio);
        String depto = departamento == null ? "" : TipoReporte.normalizar(departamento);
        List<Map<String, Object>> candidatas = jdbc.queryForList("""
                SELECT f.id AS factura, a.id AS asignacion, a.municipio, a.creada_en
                FROM factura f JOIN asignacion a ON a.id = f.asignacion_id
                WHERE f.estado IN ('registrada', 'pagada')
                  AND (?::bigint IS NULL OR a.id = ?::bigint)
                  AND EXISTS (SELECT 1 FROM recibido r WHERE r.factura_id = f.id)
                  AND NOT EXISTS (SELECT 1 FROM alerta l WHERE l.factura_id = f.id AND l.tipo = ?)
                ORDER BY f.id""", asignacionId, asignacionId, TIPO_ALERTA);
        List<Long> abiertas = new ArrayList<>();
        for (Map<String, Object> c : candidatas) {
            String suMunicipio = (String) c.get("municipio");
            if (mun != null && !VeeduriaService.mismoMunicipio(suMunicipio, mun, depto)) {
                continue;
            }
            long asignacion = ((Number) c.get("asignacion")).longValue();
            long factura = ((Number) c.get("factura")).longValue();
            Set<String> qr = new HashSet<>(jdbc.queryForList("""
                    SELECT DISTINCT respondente FROM entrega_confirmacion WHERE asignacion_id = ? AND respuesta = 'no_llego'""",
                    String.class, asignacion));
            Set<String> veeduria = new HashSet<>();
            jdbc.query("""
                    SELECT r.reportante, v.municipio, v.departamento FROM veeduria_reporte r
                    JOIN veeduria_alerta v ON v.id = r.alerta_id
                    WHERE r.tipo = 'no_llego' AND r.creado_en >= ?""", rs -> {
                if (mismoLugar(suMunicipio, rs.getString("municipio"), rs.getString("departamento"))) {
                    veeduria.add(rs.getString("reportante"));
                }
            }, c.get("creada_en"));
            Set<String> personas = new HashSet<>(qr);
            personas.addAll(veeduria);
            if (personas.size() >= umbral) {
                abiertas.add(alertar(factura, asignacion, suMunicipio, personas.size(), qr.size(), veeduria.size()));
            }
        }
        return abiertas;
    }

    private static boolean mismoLugar(String deLaAsignacion, String municipio, String departamento) {
        return VeeduriaService.mismoMunicipio(deLaAsignacion, TipoReporte.normalizar(municipio),
                departamento == null ? "" : TipoReporte.normalizar(departamento));
    }

    private long alertar(long factura, long asignacion, String municipio, int personas, int porQr, int porVeeduria) {
        String evidencia = ("La comunidad reporta que la entrega no llegó: %d personas distintas (%d por el QR de la orden de "
                + "entrega, %d por la veeduría ciudadana de %s), y la factura ya tiene recibido. El pago de esta factura queda "
                + "retenido (F10) y la alerta es prioritaria para el supervisor. Reporte ciudadano, sin verificar.")
                .formatted(personas, porQr, porVeeduria, municipio);
        long alerta = jdbc.queryForObject("INSERT INTO alerta (tipo, factura_id, evidencia) VALUES (?, ?, ?) RETURNING id",
                Long.class, TIPO_ALERTA, factura, evidencia);
        ledger.append("alerta #%d abierta | %s | factura #%d | asignación #%d | radar ciudadano | estado %s"
                .formatted(alerta, TIPO_ALERTA, factura, asignacion, movimientos.huella()));
        log.info("radar entrega_fantasma alerta={} factura={} personas={}", alerta, factura, personas);
        return alerta;
    }

    // ─── Lo que ven los funcionarios ───

    public Optional<Foto.Limpia> foto(long id) {
        return jdbc.query("SELECT tipo, ancho, alto, bytes, sha256 FROM entrega_foto WHERE id = ?",
                (rs, n) -> new Foto.Limpia(rs.getString("tipo"), rs.getInt("ancho"), rs.getInt("alto"), rs.getBytes("bytes"),
                        rs.getString("sha256")), id).stream().findFirst();
    }

    /**
     * Respuestas por asignación con QR. Los conteos van con k-anonimato: de 1 a 4 salen como «<5». Quien decide es
     * el supervisor desde la alerta, que trae el número real en su evidencia.
     */
    public List<Map<String, Object>> resumen() {
        return jdbc.query("""
                SELECT a.id, a.item, a.municipio, a.proveedor, q.emitido_en,
                       count(c.id) FILTER (WHERE c.respuesta = 'llego') AS llego,
                       count(c.id) FILTER (WHERE c.respuesta = 'no_llego') AS no_llego,
                       count(c.id) FILTER (WHERE c.respuesta = 'incompleto') AS incompleto,
                       count(c.foto_id) AS fotos,
                       (SELECT min(l.id) FROM alerta l JOIN factura f ON f.id = l.factura_id
                        WHERE f.asignacion_id = a.id AND l.tipo = 'entrega_fantasma' AND l.estado = 'abierta') AS alerta
                FROM entrega_qr q JOIN asignacion a ON a.id = q.asignacion_id
                LEFT JOIN entrega_confirmacion c ON c.asignacion_id = a.id
                GROUP BY a.id, a.item, a.municipio, a.proveedor, q.emitido_en ORDER BY a.id DESC LIMIT 500""", (rs, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("asignacionId", rs.getLong("id"));
            m.put("item", rs.getString("item"));
            m.put("municipio", rs.getString("municipio"));
            m.put("proveedor", rs.getString("proveedor"));
            m.put("emitido", instante(rs.getObject("emitido_en", OffsetDateTime.class)));
            List<Object> celdas = KAnonimato.grupo(List.of(rs.getLong("llego"), rs.getLong("no_llego"), rs.getLong("incompleto")));
            m.put("llego", celdas.get(0));
            m.put("noLlego", celdas.get(1));
            m.put("incompleto", celdas.get(2));
            m.put("fotos", KAnonimato.celda(rs.getLong("fotos")));
            m.put("alertaAbierta", rs.getObject("alerta", Long.class));
            m.put("verificado", false);
            return m;
        });
    }

    // ─── utilidades ───

    private Optional<Map<String, Object>> asignacionDe(String token) {
        if (token == null) {
            return Optional.empty();
        }
        return jdbc.queryForList("""
                SELECT a.item, a.unidad, a.cantidad, a.municipio FROM entrega_qr q JOIN asignacion a ON a.id = q.asignacion_id
                WHERE q.token_sha256 = ?""", TokenQr.sha256(token)).stream().findFirst();
    }

    private static ResponseStatusException noExiste() {
        // El mismo mensaje para un token mal escrito, inventado o rotado: no se distingue cuál.
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "ese código de entrega no existe o ya no sirve");
    }

    private void exigirSecreto() {
        if (secreto.length == 0) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "el radar ciudadano necesita VEEDURIA_SECRETO o VEEDURIA_TOKEN configurado");
        }
    }

    /**
     * Límite por IP de las lecturas y respuestas de un QR, aparte del de escrituras de LimitesFilter: la página del QR
     * es un GET y LimitesFilter no cuenta los GET.
     * El bot pasa null: todos sus pedidos salen de la misma IP; a él lo limita la huella de cada chat.
     * ponytail: en memoria y por minuto fijo, como LimitesFilter.
     */
    private synchronized void limitarIp(String ip) {
        if (ip == null) {
            return;
        }
        long ahora = System.nanoTime();
        if (ahora - inicioMinuto >= Duration.ofMinutes(1).toNanos()) {
            porIp.clear();
            inicioMinuto = ahora;
        }
        if (porIp.merge(ip, 1, Integer::sum) > limiteIpPorMinuto) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "demasiadas consultas; intenta en un minuto");
        }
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

    private static Instant instante(Object fecha) {
        return switch (fecha) {
            case OffsetDateTime o -> o.toInstant();
            case Timestamp t -> t.toInstant();
            case null, default -> null;
        };
    }
}
