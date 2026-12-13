package com.hackcroma.blockchain.application;

import com.hackcroma.blockchain.BlockchainModule;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.blockchain.domain.BlockRepository;
import com.hackcroma.blockchain.domain.ChainHasher;
import com.hackcroma.blockchain.domain.EstadoActual;
import com.hackcroma.blockchain.domain.Rfc3161;
import com.hackcroma.blockchain.domain.Tsa;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Ancla la cadena afuera: un sello de tiempo RFC 3161 de una autoridad pública sobre el SHA-256 de
 * «cabeza de la cadena + huella del estado». Solo ese hash sale del servidor.
 *
 * Qué prueba: que en la fecha que firmó la TSA la cadena terminaba en ese bloque y los datos tenían esa huella.
 * Quien reescriba la cadena entera después (con acceso a la base) ya no puede fingir que siempre fue así.
 *
 * Si la TSA no responde o responde algo que no sella nuestro hash, no se guarda nada y solo queda el log.
 */
@Service
@BlockchainModule
public class SelloService {

    private static final Logger log = LoggerFactory.getLogger(SelloService.class);
    private static final SecureRandom AZAR = new SecureRandom();

    private final JdbcTemplate jdbc;
    private final BlockRepository bloques;
    private final ObjectProvider<EstadoActual> estado;
    private final Tsa tsa;
    private final TransactionTemplate foto;
    private final X509Certificate raiz;

    /** El nonce de cada solicitud. Las pruebas lo fijan para usar una respuesta grabada. */
    Supplier<BigInteger> nonces = () -> new BigInteger(64, AZAR);

    public SelloService(JdbcTemplate jdbc, BlockRepository bloques, ObjectProvider<EstadoActual> estado, Tsa tsa,
                        PlatformTransactionManager transacciones, @Value("${sello.tsa-ca:}") String raiz) {
        this.jdbc = jdbc;
        this.bloques = bloques;
        this.estado = estado;
        this.tsa = tsa;
        this.foto = new TransactionTemplate(transacciones);
        this.foto.setReadOnly(true);
        this.foto.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        this.raiz = cargarRaiz(raiz);
    }

    /** Un sello guardado, con su comprobación hecha al leerlo (no la guardada: así se nota si alguien cambió el token). */
    public record Sello(long id, Long bloqueId, String hashCadena, String huellaEstado, String mensaje,
                        String hashSellado, String tsaUrl, String serial, Instant selladoEn, Instant creadoEn,
                        Verificacion verificacion) {
    }

    /** `estado`: verificado, sin_verificar_firma (sello bien hecho pero sin certificado para comprobar) o invalido. */
    public record Verificacion(String estado, boolean hashCoincide, Boolean firmaValida, Boolean cadenaConfiable,
                               String firmante, String detalle) {
    }

    /** El texto que se resume con SHA-256. Es lo que reconstruye scripts/sellar_cadena.sh. */
    public static String mensaje(String hashCadena, String huellaEstado) {
        return "cadena " + hashCadena + " | estado " + huellaEstado;
    }

    /** Sella el estado de ahora. Vacío si la TSA falló: no se guardó nada. */
    public Optional<Sello> sellar() {
        String[] ahora = foto.execute(s -> {
            Optional<Block> ultimo = bloques.findLast();
            EstadoActual e = estado.getIfAvailable();
            return new String[] {ultimo.map(b -> String.valueOf(b.id())).orElse(null),
                    ultimo.map(Block::hash).orElse(ChainHasher.GENESIS), e == null ? EstadoActual.VACIO : e.huella()};
        });
        return sellar(ahora[0] == null ? null : Long.parseLong(ahora[0]), ahora[1], ahora[2]);
    }

    /** ¿Cambió la cadena o el estado desde el último sello? El sellado programado no repite el mismo hash. */
    public boolean hayNovedad() {
        String[] ahora = foto.execute(s -> {
            EstadoActual e = estado.getIfAvailable();
            return new String[] {bloques.findLast().map(Block::hash).orElse(ChainHasher.GENESIS),
                    e == null ? EstadoActual.VACIO : e.huella()};
        });
        return jdbc.queryForList("SELECT hash_cadena, huella_estado FROM sello_tiempo ORDER BY id DESC LIMIT 1").stream()
                .noneMatch(f -> ahora[0].equals(f.get("hash_cadena")) && ahora[1].equals(f.get("huella_estado")));
    }

    Optional<Sello> sellar(Long bloqueId, String hashCadena, String huella) {
        String texto = mensaje(hashCadena, huella);
        byte[] hash = sha256(texto);
        BigInteger nonce = nonces.get();
        byte[] respuesta;
        try {
            respuesta = tsa.sellar(Rfc3161.solicitud(hash, nonce));
        } catch (IOException | RuntimeException e) {
            log.warn("la TSA {} no selló la cadena; no se guarda nada: {}", tsa.url(), e.getMessage());
            return Optional.empty();
        }
        Rfc3161.Comprobacion c;
        try {
            c = Rfc3161.comprobar(respuesta, hash, nonce, raiz);
        } catch (IllegalArgumentException e) {
            log.warn("la respuesta de la TSA {} no es un sello válido; no se guarda: {}", tsa.url(), e.getMessage());
            return Optional.empty();
        }
        if (!c.valido()) {
            log.warn("el sello de la TSA {} no se pudo verificar; no se guarda: {}", tsa.url(), c.detalle());
            return Optional.empty();
        }
        Long id = jdbc.queryForObject("""
                INSERT INTO sello_tiempo (bloque_id, hash_cadena, huella_estado, hash_sellado, tsa_url, respuesta, serial, sellado_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""", Long.class, bloqueId, hashCadena, huella,
                HexFormat.of().formatHex(hash), tsa.url(), respuesta, c.serial(), c.fecha().atOffset(java.time.ZoneOffset.UTC));
        log.info("cadena sellada por {} en {} (sello #{}, hash {})", tsa.url(), c.fecha(), id, HexFormat.of().formatHex(hash));
        return buscar(id);
    }

    /** Los últimos 100, el más reciente primero, cada uno comprobado otra vez. */
    public List<Sello> listar() {
        return jdbc.query("SELECT * FROM sello_tiempo ORDER BY id DESC LIMIT 100", (rs, n) -> sello(rs));
    }

    public Optional<Sello> buscar(long id) {
        return jdbc.query("SELECT * FROM sello_tiempo WHERE id = ?", (rs, n) -> sello(rs), id).stream().findFirst();
    }

    /** El token tal cual lo firmó la TSA, para `openssl ts -verify`. */
    public Optional<byte[]> respuesta(long id) {
        return jdbc.query("SELECT respuesta FROM sello_tiempo WHERE id = ?", (rs, n) -> rs.getBytes(1), id).stream().findFirst();
    }

    private Sello sello(java.sql.ResultSet rs) throws java.sql.SQLException {
        String hashCadena = rs.getString("hash_cadena");
        String huella = rs.getString("huella_estado");
        String hashSellado = rs.getString("hash_sellado").trim();
        String texto = mensaje(hashCadena, huella);
        Verificacion v;
        if (!HexFormat.of().formatHex(sha256(texto)).equals(hashSellado)) {
            v = new Verificacion("invalido", false, null, null, null, "el hash guardado no es el de la cabeza y la huella");
        } else {
            try {
                Rfc3161.Comprobacion c = Rfc3161.comprobar(rs.getBytes("respuesta"), HexFormat.of().parseHex(hashSellado), null, raiz);
                String e = !c.valido() ? "invalido" : Boolean.TRUE.equals(c.firmaValida()) ? "verificado" : "sin_verificar_firma";
                v = new Verificacion(e, c.hashCoincide(), c.firmaValida(), c.cadenaConfiable(), c.firmante(), c.detalle());
            } catch (IllegalArgumentException ex) {
                v = new Verificacion("invalido", false, null, null, null, ex.getMessage());
            }
        }
        Object bloque = rs.getObject("bloque_id");
        return new Sello(rs.getLong("id"), bloque == null ? null : ((Number) bloque).longValue(), hashCadena, huella, texto,
                hashSellado, rs.getString("tsa_url"), rs.getString("serial"),
                rs.getObject("sellado_en", OffsetDateTime.class).toInstant(),
                rs.getObject("creado_en", OffsetDateTime.class).toInstant(), v);
    }

    static byte[] sha256(String texto) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** La raíz de confianza de la TSA (PEM). Sin ella se comprueba la firma, no la cadena de certificados. */
    private static X509Certificate cargarRaiz(String ruta) {
        if (ruta == null || ruta.isBlank()) {
            return null;
        }
        try (InputStream in = new FileInputStream(ruta)) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        } catch (IOException | java.security.cert.CertificateException e) {
            log.warn("no se pudo leer la raíz de la TSA en {}: {}", ruta, e.getMessage());
            return null;
        }
    }
}
