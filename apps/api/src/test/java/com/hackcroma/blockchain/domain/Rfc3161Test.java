package com.hackcroma.blockchain.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;

/**
 * Con una respuesta grabada de una TSA de prueba de openssl (src/test/resources/sello/generar.sh). Sin red.
 */
public class Rfc3161Test {

    public static final String CABEZA = "f".repeat(64);
    public static final String HUELLA = "0123456789abcdef0123456789abcdef";

    public static byte[] recurso(String nombre) throws IOException {
        try (InputStream in = Rfc3161Test.class.getResourceAsStream("/sello/" + nombre)) {
            return in.readAllBytes();
        }
    }

    public static BigInteger nonce() throws IOException {
        return new BigInteger(new String(recurso("nonce.txt"), StandardCharsets.US_ASCII).trim().substring(2), 16);
    }

    static X509Certificate raiz() throws Exception {
        try (InputStream in = Rfc3161Test.class.getResourceAsStream("/sello/ca.crt")) {
            return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(in);
        }
    }

    static byte[] hash() throws Exception {
        return MessageDigest.getInstance("SHA-256")
                .digest(("cadena " + CABEZA + " | estado " + HUELLA).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void leeElTokenGrabado() throws Exception {
        Rfc3161.Token t = Rfc3161.leer(recurso("respuesta.tsr"));

        assertThat(t.estado()).isZero();
        assertThat(t.hash()).isEqualTo(hash());
        assertThat(t.nonce()).isEqualTo(nonce());
        assertThat(t.politica()).isEqualTo("1.2.3.4.1");
        assertThat(t.fecha()).isAfter(Instant.parse("2026-01-01T00:00:00Z"));
        assertThat(t.certificados()).hasSize(1);
    }

    @Test
    void conLaRaizTodoCuadra() throws Exception {
        Rfc3161.Comprobacion c = Rfc3161.comprobar(recurso("respuesta.tsr"), hash(), nonce(), raiz());

        assertThat(c.hashCoincide()).isTrue();
        assertThat(c.nonceCoincide()).isTrue();
        assertThat(c.firmaValida()).isTrue();
        assertThat(c.cadenaConfiable()).isTrue();
        assertThat(c.firmante()).contains("TSA de prueba");
        assertThat(c.valido()).isTrue();
    }

    @Test
    void sinRaizSeCompruebaLaFirmaPeroNoLaCadena() throws Exception {
        Rfc3161.Comprobacion c = Rfc3161.comprobar(recurso("respuesta.tsr"), hash(), null, null);

        assertThat(c.firmaValida()).isTrue();
        assertThat(c.cadenaConfiable()).isNull();
        assertThat(c.valido()).isTrue();
        assertThat(c.detalle()).contains("openssl ts -verify");
    }

    @Test
    void otroHashOtroNonceUOtraRaizNoPasan() throws Exception {
        byte[] otro = hash();
        otro[0] ^= 1;
        assertThat(Rfc3161.comprobar(recurso("respuesta.tsr"), otro, null, null).valido()).isFalse();
        assertThat(Rfc3161.comprobar(recurso("respuesta.tsr"), hash(), BigInteger.TWO, null).valido()).isFalse();
        // El firmante no es raíz de sí mismo: la cadena hasta él no se arma.
        X509Certificate tsa = Rfc3161.leer(recurso("respuesta.tsr")).certificados().getFirst();
        assertThat(Rfc3161.comprobar(recurso("respuesta.tsr"), hash(), null, tsa).cadenaConfiable()).isFalse();
    }

    @Test
    void unByteCambiadoEnElTstInfoRompeLaFirma() throws Exception {
        byte[] respuesta = recurso("respuesta.tsr");
        byte[] tst = Rfc3161.leer(respuesta).tstInfo();
        int donde = indice(respuesta, tst);
        // Se cambia un byte del número de serie: sigue siendo DER válido, pero ya no es lo que se firmó.
        byte[] serial = HexFormat.of().parseHex(Rfc3161.leer(respuesta).serial());
        int enSerial = indice(Arrays.copyOfRange(respuesta, donde, donde + tst.length), serial);
        respuesta[donde + enSerial + serial.length - 1] ^= 1;

        Rfc3161.Comprobacion c = Rfc3161.comprobar(respuesta, hash(), null, null);

        assertThat(c.firmaValida()).isFalse();
        assertThat(c.valido()).isFalse();
    }

    @Test
    void basuraOTruncadoEsUnErrorClaro() throws Exception {
        byte[] respuesta = recurso("respuesta.tsr");
        assertThatThrownBy(() -> Rfc3161.leer(Arrays.copyOf(respuesta, respuesta.length - 10)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Rfc3161.leer("<html>error</html>".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(IllegalArgumentException.class);
        // Rechazo de la TSA: PKIStatus 2 (rejection), sin token.
        byte[] rechazo = Rfc3161.tlv(0x30, Rfc3161.tlv(0x30, Rfc3161.tlv(0x02, new byte[] {2})));
        assertThatThrownBy(() -> Rfc3161.leer(rechazo)).hasMessageContaining("no concedió");
    }

    @Test
    void laSolicitudEsDerDeRfc3161() throws Exception {
        byte[] pedido = Rfc3161.solicitud(hash(), new BigInteger("9880C7569DB1CB55", 16));

        // SEQUENCE { INTEGER 1, SEQUENCE { SEQUENCE { OID sha256, NULL }, OCTET STRING[32] }, INTEGER nonce, BOOLEAN true }
        assertThat(HexFormat.of().formatHex(pedido)).startsWith("30" + "44" + "020101" + "3031" + "300d"
                + "0609608648016503040201" + "0500" + "0420" + HexFormat.of().formatHex(hash()));
        assertThat(HexFormat.of().formatHex(pedido)).endsWith("0209009880c7569db1cb55" + "0101ff");
        // Para revisarla a mano: openssl ts -query -in target/solicitud-prueba.tsq -text
        Files.write(Path.of("target", "solicitud-prueba.tsq"), pedido);
    }

    @Test
    void fechaGeneralizada() {
        assertThat(Rfc3161.fecha("20261212183005Z")).isEqualTo(Instant.parse("2026-12-12T18:30:05Z"));
        assertThat(Rfc3161.fecha("20261212183005.25Z")).isEqualTo(Instant.parse("2026-12-12T18:30:05.250Z"));
        assertThatThrownBy(() -> Rfc3161.fecha("20261212183005")).isInstanceOf(IllegalArgumentException.class);
    }

    private static int indice(byte[] dentro, byte[] buscado) {
        for (int i = 0; i + buscado.length <= dentro.length; i++) {
            if (Arrays.equals(Arrays.copyOfRange(dentro, i, i + buscado.length), buscado)) {
                return i;
            }
        }
        throw new AssertionError("no está");
    }
}
