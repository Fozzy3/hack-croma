package com.hackcroma.ciudadania.application;

import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.ciudadania.domain.DiasHabiles;
import com.hackcroma.ciudadania.domain.Documento;
import com.hackcroma.ciudadania.domain.Ruta;
import com.hackcroma.radar.domain.TokenQr;
import com.hackcroma.shared.Huella;
import com.hackcroma.shared.Identidad;
import com.hackcroma.shared.KAnonimato;
import com.hackcroma.shared.Movimientos;
import com.hackcroma.shared.modo.ModoDatos;
import com.hackcroma.veeduria.application.VeeduriaService;
import com.hackcroma.veeduria.domain.Saneador;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lo que hace una persona con su ayuda: verla, reportar una novedad y abrir una petición, una veeduría o una tutela
 * (docs/ciudadania.md). Cada consulta lleva el dueño que resolvió el servidor: lo de otra persona responde 404, igual que
 * lo que no existe. Los funcionarios no ven casos, solo el conteo con k-anonimato.
 */
@Service
public class CiudadaniaService {

    private static final int CASOS_MAXIMO = 20;
    private static final SecureRandom AZAR = new SecureRandom();

    private final JdbcTemplate jdbc;
    private final Movimientos movimientos;
    private final LedgerService ledger;
    private final ModoDatos modo;
    private final ObjectProvider<VeeduriaService> veeduria;
    private final String llave;

    public CiudadaniaService(JdbcTemplate jdbc, Movimientos movimientos, LedgerService ledger, ModoDatos modo,
                             ObjectProvider<VeeduriaService> veeduria, @Value("${llamadas.telefono.sal:}") String llave) {
        this.jdbc = jdbc;
        this.movimientos = movimientos;
        this.ledger = ledger;
        this.modo = modo;
        this.veeduria = veeduria;
        this.llave = llave.isBlank() ? "solo-para-desarrollo-cambiar" : llave;
    }

    public record Ayuda(long id, String item, String unidad, String municipio, String entidad, String etapa, String respuesta) {
    }

    public record Novedad(String ticket, String tipo, String texto, Instant creadaEn) {
    }

    public record Evento(String que, Instant cuando) {
    }

    /** `limite`: hasta cuándo tiene la entidad para responder una petición ya presentada. */
    public record Caso(String numero, String ruta, String estado, boolean urgente, Long ayudaId, String entidad, String municipio,
                       String hechos, String pide, String documento, String huella, Instant creadoEn, LocalDate presentadoEl,
                       String presentadoEn, String radicado, LocalDate limite, boolean vencido, List<Evento> eventos) {
    }

    public record Cuenta(List<Ayuda> ayudas, List<Novedad> novedades, List<Caso> casos) {
    }

    /** `clave` solo en la demo y solo esta vez: la base guarda su huella. Con datos reales manda la sesión de Google. */
    public record Entrada(String clave, Long ayudaId) {
    }

    /** `entidad` y `municipio` salen de la ayuda si se ata a una. `consentimiento` debe llegar en true. */
    public record Solicitud(String ruta, Long ayudaId, String entidad, String municipio, String hechos, String pide,
                            boolean urgente, boolean consentimiento) {
    }

    public record Presentacion(LocalDate fecha, String donde, String radicado) {
    }

    // ─── Quién es ───

    /** El dueño de la petición, según el servidor. Nunca un rol ni un id que mande la pantalla. */
    public long dueno(String clave) {
        Optional<Long> id = modo.real()
                ? Optional.of(porCorreo())
                : Optional.ofNullable(TokenQr.normalizar(clave)).flatMap(c -> jdbc.queryForList(
                        "SELECT id FROM ciudadano WHERE clave_sha256 = ?", Long.class, Huella.sha256(c)).stream().findFirst());
        return id.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                "esa clave ya no sirve; entra de nuevo (la demo se reinicia cada pocas horas)"));
    }

    private long porCorreo() {
        String correo = Identidad.actual().filter(q -> q.contains("@")).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "entra con Google para ver lo tuyo"));
        String hmac = hmac("ciudadania|" + correo);
        jdbc.update("INSERT INTO ciudadano (correo_hmac) VALUES (?) ON CONFLICT (correo_hmac) DO NOTHING", hmac);
        return jdbc.queryForObject("SELECT id FROM ciudadano WHERE correo_hmac = ?", Long.class, hmac);
    }

    /** Una persona ficticia por visitante, con dos entregas de la demo a su nombre. */
    @Transactional
    public Entrada entrarDemo() {
        modo.soloEnDemo("la persona de ejemplo");
        Nuevo n = nuevo();
        jdbc.update("""
                INSERT INTO ciudadano_ayuda (ciudadano_id, asignacion_id)
                SELECT ?, id FROM asignacion WHERE estado = 'aceptada' ORDER BY id DESC LIMIT 2""", n.id());
        return new Entrada(n.clave(), null);
    }

    /** El pase de la llamada: se gasta aquí y ata esa entrega a la persona. Sirve para retomar si la llamada se cortó. */
    @Transactional
    public Entrada entrarConPase(String pase, String clave) {
        String p = TokenQr.normalizar(pase);
        Map<String, Object> l = (p == null ? List.<Map<String, Object>>of() : jdbc.queryForList("""
                UPDATE llamada SET pase_sha256 = NULL FROM factura f
                WHERE f.id = llamada.factura_id AND llamada.pase_sha256 = ? RETURNING llamada.id, f.asignacion_id""",
                Huella.sha256(p))).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ese pase no existe o ya se usó"));
        Nuevo n = modo.real() || clave != null ? new Nuevo(dueno(clave), null) : nuevo();
        atar(n.id(), (Long) l.get("asignacion_id"), (Long) l.get("id"));
        return new Entrada(n.clave(), (Long) l.get("asignacion_id"));
    }

    private record Nuevo(long id, String clave) {
    }

    private Nuevo nuevo() {
        String clave = TokenQr.azar();
        return new Nuevo(jdbc.queryForObject("INSERT INTO ciudadano (clave_sha256) VALUES (?) RETURNING id", Long.class,
                Huella.sha256(clave)), clave);
    }

    /** Con el código del QR impreso en la orden de entrega. */
    @Transactional
    public void agregarAyuda(long dueno, String token) {
        String t = TokenQr.normalizar(token);
        Long asignacion = (t == null ? List.<Long>of() : jdbc.queryForList(
                "SELECT asignacion_id FROM entrega_qr WHERE token_sha256 = ?", Long.class, Huella.sha256(t))).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "ese código no es de ninguna entrega"));
        atar(dueno, asignacion, null);
    }

    private void atar(long dueno, long asignacion, Long llamada) {
        jdbc.update("""
                INSERT INTO ciudadano_ayuda (ciudadano_id, asignacion_id, llamada_id) VALUES (?, ?, ?)
                ON CONFLICT (ciudadano_id, asignacion_id) DO UPDATE SET llamada_id = COALESCE(EXCLUDED.llamada_id, ciudadano_ayuda.llamada_id)""",
                dueno, asignacion, llamada);
    }

    /** Quiere hablar con una persona: queda anotado en la llamada para el supervisor. */
    @Transactional
    public void pedirPersona(String pase) {
        String p = TokenQr.normalizar(pase);
        if (p == null || jdbc.update("UPDATE llamada SET pidio_persona_en = COALESCE(pidio_persona_en, now()) WHERE pase_sha256 = ?",
                Huella.sha256(p)) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "ese pase no existe o ya se usó");
        }
    }

    /** Borra a la persona, sus casos y sus vínculos. Los reportes de novedad quedan, sin relación con ella. */
    @Transactional
    public void olvidar(long dueno) {
        jdbc.update("DELETE FROM ciudadano WHERE id = ?", dueno);
    }

    // ─── Lo suyo ───

    @Transactional(readOnly = true)
    public Cuenta cuenta(long dueno) {
        List<Ayuda> ayudas = jdbc.query("""
                SELECT a.id, a.item, a.unidad, a.municipio, ac.nombre, l.respuesta,
                       CASE WHEN EXISTS (SELECT 1 FROM factura f WHERE f.asignacion_id = a.id AND f.estado = 'pagada') THEN 'pagada'
                            WHEN EXISTS (SELECT 1 FROM factura f JOIN recibido r ON r.factura_id = f.id WHERE f.asignacion_id = a.id) THEN 'recibida'
                            WHEN EXISTS (SELECT 1 FROM factura f WHERE f.asignacion_id = a.id AND f.estado = 'registrada') THEN 'facturada'
                            ELSE 'contratada' END AS etapa
                FROM ciudadano_ayuda c JOIN asignacion a ON a.id = c.asignacion_id JOIN actor ac ON ac.id = a.actor_id
                LEFT JOIN llamada l ON l.id = c.llamada_id
                WHERE c.ciudadano_id = ? ORDER BY c.creada_en DESC, a.id DESC""", (rs, n) -> new Ayuda(rs.getLong("id"), rs.getString("item"),
                rs.getString("unidad"), rs.getString("municipio"), rs.getString("nombre"), rs.getString("etapa"), rs.getString("respuesta")), dueno);
        List<Novedad> novedades = jdbc.query("""
                SELECT r.id, r.tipo, r.texto, r.creado_en FROM ciudadano_novedad n JOIN veeduria_reporte r ON r.id = n.reporte_id
                WHERE n.ciudadano_id = ? ORDER BY r.id DESC""", (rs, n) -> new Novedad(VeeduriaService.ticket(rs.getLong("id")),
                rs.getString("tipo"), rs.getString("texto"), rs.getObject("creado_en", OffsetDateTime.class).toInstant()), dueno);
        return new Cuenta(ayudas, novedades, casos(dueno, null));
    }

    public VeeduriaService.Recibo reportar(long dueno, String texto, String municipio) {
        VeeduriaService v = veeduria.getIfAvailable(() -> {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "los reportes ciudadanos están apagados");
        });
        VeeduriaService.Recibo r = v.reportar(new VeeduriaService.Pedido(texto, null, null, municipio, "web", "ciudadano:" + dueno));
        jdbc.update("INSERT INTO ciudadano_novedad (ciudadano_id, reporte_id) VALUES (?, ?)", dueno, r.reporte());
        return r;
    }

    // ─── Casos ───

    public Caso caso(long dueno, String numero) {
        return casos(dueno, numero).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no tienes un caso con ese número"));
    }

    @Transactional
    public Caso abrir(long dueno, Solicitud s) {
        if (!s.consentimiento()) {
            throw new IllegalArgumentException("para abrir el caso hace falta su autorización de datos personales");
        }
        Limpia l = limpiar(dueno, s);
        // El candado de la persona, para que dos toques no pasen el máximo.
        jdbc.queryForObject("SELECT id FROM ciudadano WHERE id = ? FOR UPDATE", Long.class, dueno);
        if (jdbc.queryForObject("SELECT count(*) FROM caso WHERE ciudadano_id = ?", Integer.class, dueno) >= CASOS_MAXIMO) {
            throw new IllegalArgumentException("ya tienes %d casos".formatted(CASOS_MAXIMO));
        }
        Long id = null;
        String numero = null;
        while (id == null) {
            int n = AZAR.nextInt(100_000_000);
            numero = "KC-%04d-%04d".formatted(n / 10_000, n % 10_000);
            id = jdbc.queryForList("""
                    INSERT INTO caso (numero, ciudadano_id, asignacion_id, ruta, urgente, entidad, municipio, hechos, pide)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT (numero) DO NOTHING RETURNING id""", Long.class, numero, dueno,
                    s.ayudaId(), l.ruta().codigo(), s.urgente(), l.entidad(), l.municipio(), l.hechos(), l.pide()).stream().findFirst().orElse(null);
        }
        anotar(id, "Abrió el caso: " + l.ruta().nombre);
        return caso(dueno, numero);
    }

    /** Se puede corregir y cambiar de ruta mientras no lo haya presentado. Si ya lo había autorizado, hay que autorizarlo otra vez. */
    @Transactional
    public Caso corregir(long dueno, String numero, Solicitud s) {
        Caso antes = exigir(dueno, numero, "borrador", "autorizado");
        Limpia l = limpiar(dueno, s);
        long id = jdbc.queryForObject("""
                UPDATE caso SET asignacion_id = ?, ruta = ?, urgente = ?, entidad = ?, municipio = ?, hechos = ?, pide = ?,
                       estado = 'borrador', autorizado_en = NULL, documento = NULL, huella = NULL
                WHERE numero = ? AND ciudadano_id = ? RETURNING id""", Long.class, s.ayudaId(), l.ruta().codigo(), s.urgente(),
                l.entidad(), l.municipio(), l.hechos(), l.pide(), numero, dueno);
        anotar(id, antes.ruta().equals(l.ruta().codigo()) ? "Corrigió el borrador" : "Cambió de ruta: " + l.ruta().nombre);
        return caso(dueno, numero);
    }

    /** La persona leyó el documento y lo aprueba. No lo presenta nadie más que ella. `huella`: la del texto que leyó. */
    @Transactional
    public Caso autorizar(long dueno, String numero, String huella) {
        movimientos.bloquear();
        Caso c = exigir(dueno, numero, "borrador");
        String actual = Huella.sha256(c.documento());
        if (!actual.equals(huella)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "el borrador cambió; léelo de nuevo antes de autorizarlo");
        }
        long id = jdbc.queryForObject("""
                UPDATE caso SET estado = 'autorizado', autorizado_en = now(), documento = ?, huella = ? WHERE numero = ? AND ciudadano_id = ?
                RETURNING id""", Long.class, c.documento(), actual, numero, dueno);
        anotar(id, "Autorizó el documento");
        ledger.append("documento ciudadano autorizado | %s | huella %s | estado %s".formatted(c.ruta(), actual, movimientos.huella()));
        return caso(dueno, numero);
    }

    /** La persona cuenta dónde y cuándo lo presentó. Desde ahí corre el plazo de la petición. */
    @Transactional
    public Caso presentado(long dueno, String numero, Presentacion p) {
        exigir(dueno, numero, "autorizado");
        LocalDate fecha = Movimientos.pasada(p.fecha(), "la fecha en que lo presentó");
        String radicado = p.radicado() == null || p.radicado().isBlank() ? null : Movimientos.texto(p.radicado(), "el radicado");
        return mover(dueno, numero, "presentado", "Dice que lo presentó el " + fecha,
                "presentado_el = ?, presentado_en = ?, radicado = ?", fecha, Movimientos.texto(p.donde(), "dónde lo presentó"), radicado);
    }

    @Transactional
    public Caso respondido(long dueno, String numero) {
        exigir(dueno, numero, "presentado");
        return mover(dueno, numero, "respondido", "Dice que le respondieron", "respuesta_en = now()");
    }

    @Transactional
    public Caso cerrar(long dueno, String numero) {
        exigir(dueno, numero, "borrador", "autorizado", "presentado", "respondido");
        return mover(dueno, numero, "cerrado", "Cerró el caso", "cerrado_en = now()");
    }

    public byte[] pdf(long dueno, String numero) {
        Caso c = caso(dueno, numero);
        return CasoPdf.generar(c.documento(), c.huella() == null
                ? "BORRADOR SIN AUTORIZAR" : "Documento autorizado por quien lo presenta. No se ha enviado a ninguna entidad.");
    }

    /** Lo público: cuántos casos hay por ruta, sin celdas que señalen a alguien. */
    public Map<String, Object> resumen() {
        Map<String, Long> n = new LinkedHashMap<>();
        for (Ruta r : Ruta.values()) {
            n.put(r.codigo(), jdbc.queryForObject("SELECT count(*) FROM caso WHERE ruta = ?", Long.class, r.codigo()));
        }
        List<Object> celdas = KAnonimato.grupo(List.copyOf(n.values()));
        Map<String, Object> salida = new LinkedHashMap<>();
        int i = 0;
        for (String ruta : n.keySet()) {
            salida.put(ruta, celdas.get(i++));
        }
        salida.put("total", KAnonimato.celda(n.values().stream().mapToLong(Long::longValue).sum()));
        return salida;
    }

    // ─── utilidades ───

    private record Limpia(Ruta ruta, String entidad, String municipio, String hechos, String pide) {
    }

    /** Sin teléfonos, documentos ni correos en el texto: esos van a mano en el papel. */
    private Limpia limpiar(long dueno, Solicitud s) {
        Ruta ruta = Ruta.de(s.ruta());
        String entidad = s.entidad();
        String municipio = s.municipio();
        if (s.ayudaId() != null) {
            Map<String, Object> a = jdbc.queryForList("""
                    SELECT ac.nombre, a.municipio FROM ciudadano_ayuda c JOIN asignacion a ON a.id = c.asignacion_id
                    JOIN actor ac ON ac.id = a.actor_id WHERE c.ciudadano_id = ? AND a.id = ?""", dueno, s.ayudaId()).stream().findFirst()
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "esa ayuda no está entre las tuyas"));
            entidad = (String) a.get("nombre");
            municipio = (String) a.get("municipio");
        }
        return new Limpia(ruta, Movimientos.texto(Saneador.limpiar(entidad), "la entidad"),
                Movimientos.texto(Saneador.limpiar(municipio), "el municipio"),
                Movimientos.texto(Saneador.limpiar(s.hechos()), "qué pasó"), Movimientos.texto(Saneador.limpiar(s.pide()), "qué pide"));
    }

    private Caso exigir(long dueno, String numero, String... estados) {
        // Con candado: autorizar y corregir a la vez no puede dejar sellado un texto que ya cambió.
        jdbc.queryForList("SELECT id FROM caso WHERE numero = ? AND ciudadano_id = ? FOR UPDATE", numero, dueno);
        Caso c = caso(dueno, numero);
        if (!List.of(estados).contains(c.estado())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "el caso ya está «%s»".formatted(c.estado()));
        }
        return c;
    }

    private Caso mover(long dueno, String numero, String estado, String evento, String campos, Object... valores) {
        Object[] args = java.util.stream.Stream.concat(java.util.stream.Stream.of(estado),
                java.util.stream.Stream.concat(java.util.Arrays.stream(valores), java.util.stream.Stream.of(numero, dueno))).toArray();
        long id = jdbc.queryForObject("UPDATE caso SET estado = ?, " + campos + " WHERE numero = ? AND ciudadano_id = ? RETURNING id",
                Long.class, args);
        anotar(id, evento);
        return caso(dueno, numero);
    }

    private void anotar(long caso, String que) {
        jdbc.update("INSERT INTO caso_evento (caso_id, que) VALUES (?, ?)", caso, que);
    }

    private List<Caso> casos(long dueno, String numero) {
        return jdbc.query("""
                SELECT c.*, a.item, a.cantidad, a.unidad FROM caso c LEFT JOIN asignacion a ON a.id = c.asignacion_id
                WHERE c.ciudadano_id = ? AND c.numero = COALESCE(?, c.numero) ORDER BY c.id DESC""", (rs, n) -> {
            Ruta ruta = Ruta.de(rs.getString("ruta"));
            LocalDate presentado = rs.getObject("presentado_el", LocalDate.class);
            LocalDate limite = ruta == Ruta.PETICION && presentado != null ? DiasHabiles.sumar(presentado, Ruta.PLAZO_PETICION) : null;
            String estado = rs.getString("estado");
            String documento = rs.getString("documento") != null ? rs.getString("documento") : Documento.redactar(new Documento.Datos(ruta, rs.getString("numero"), rs.getString("entidad"),
                    rs.getString("municipio"), rs.getString("item"), rs.getString("hechos"), rs.getString("pide"), rs.getBoolean("urgente")));
            return new Caso(rs.getString("numero"), ruta.codigo(), estado, rs.getBoolean("urgente"),
                    (Long) rs.getObject("asignacion_id"), rs.getString("entidad"), rs.getString("municipio"), rs.getString("hechos"),
                    rs.getString("pide"), documento, rs.getString("huella"), rs.getObject("creado_en", OffsetDateTime.class).toInstant(),
                    presentado, rs.getString("presentado_en"), rs.getString("radicado"), limite,
                    limite != null && estado.equals("presentado") && Movimientos.hoy().isAfter(limite), eventos(rs.getLong("id")));
        }, dueno, numero);
    }

    private List<Evento> eventos(long caso) {
        return jdbc.query("SELECT que, cuando FROM caso_evento WHERE caso_id = ? ORDER BY id", (rs, n) ->
                new Evento(rs.getString("que"), rs.getObject("cuando", OffsetDateTime.class).toInstant()), caso);
    }

    private String hmac(String valor) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(llave.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(valor.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
