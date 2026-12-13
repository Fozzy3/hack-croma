package com.hackcroma.blockchain.domain;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Sello de tiempo RFC 3161 sin librerías: arma la solicitud (TimeStampReq) y lee y comprueba la respuesta
 * (TimeStampResp) con lo que trae Java. Solo DER, que es lo que devuelven las TSA (freetsa.org, openssl ts).
 *
 * Qué se comprueba:
 * - Que el token sella exactamente nuestro hash (messageImprint) con SHA-256, y el nonce de la solicitud.
 * - La firma CMS: el atributo messageDigest es el hash del TSTInfo y la firma de los atributos cuadra con la llave
 *   de un certificado incluido en el token, que tiene el uso «timeStamping» y estaba vigente en esa fecha.
 * - La cadena hasta una raíz de confianza, solo si se configuró una (SELLO_TSA_CA). Sin raíz, la firma prueba que la
 *   firmó quien tiene ese certificado, no que sea la TSA de verdad: para eso, `openssl ts -verify -CAfile`.
 *
 * No se revisan CRL ni OCSP.
 */
public final class Rfc3161 {

    private static final String SHA256 = "2.16.840.1.101.3.4.2.1";
    private static final String TST_INFO = "1.2.840.113549.1.9.16.1.4";
    private static final String SIGNED_DATA = "1.2.840.113549.1.7.2";
    private static final String MESSAGE_DIGEST = "1.2.840.113549.1.9.4";
    private static final String TIME_STAMPING = "1.3.6.1.5.5.7.3.8";

    private static final Map<String, String> DIGESTS = Map.of(
            "1.3.14.3.2.26", "SHA-1", SHA256, "SHA-256", "2.16.840.1.101.3.4.2.2", "SHA-384",
            "2.16.840.1.101.3.4.2.3", "SHA-512");

    private static final Map<String, String> FIRMAS = Map.of(
            "1.2.840.113549.1.1.5", "SHA1withRSA", "1.2.840.113549.1.1.11", "SHA256withRSA",
            "1.2.840.113549.1.1.12", "SHA384withRSA", "1.2.840.113549.1.1.13", "SHA512withRSA",
            "1.2.840.10045.4.3.2", "SHA256withECDSA", "1.2.840.10045.4.3.3", "SHA384withECDSA",
            "1.2.840.10045.4.3.4", "SHA512withECDSA");

    /** Llave «desnuda» (rsaEncryption, ecPublicKey): el hash sale del digestAlgorithm del firmante. */
    private static final Map<String, String> LLAVES = Map.of(
            "1.2.840.113549.1.1.1", "RSA", "1.2.840.10045.2.1", "ECDSA");

    private Rfc3161() {
    }

    /** El token leído: lo que firmó la TSA. */
    public record Token(int estado, byte[] hash, String algoritmo, String serial, Instant fecha, BigInteger nonce,
                        String politica, byte[] tstInfo, byte[] signerInfo, List<X509Certificate> certificados) {
    }

    /**
     * El resultado de comprobar un token. `firmaValida` y `cadenaConfiable` son null cuando no se pudo
     * comprobar (sin certificado en el token o sin raíz configurada); false es que se comprobó y falló.
     */
    public record Comprobacion(boolean hashCoincide, Boolean nonceCoincide, Boolean firmaValida, Boolean cadenaConfiable,
                               Instant fecha, String serial, String politica, String firmante, String detalle) {

        /** Lo mínimo para confiar: sella nuestro hash y la firma no falló. */
        public boolean valido() {
            return hashCoincide && !Boolean.FALSE.equals(nonceCoincide) && !Boolean.FALSE.equals(firmaValida)
                    && !Boolean.FALSE.equals(cadenaConfiable);
        }
    }

    /** TimeStampReq v1 con SHA-256, el nonce y certReq = true para que la TSA incluya su certificado. */
    public static byte[] solicitud(byte[] hash, BigInteger nonce) {
        if (hash.length != 32) {
            throw new IllegalArgumentException("se sella un SHA-256: 32 bytes");
        }
        byte[] algoritmo = tlv(0x30, concatenar(oid(SHA256), new byte[] {0x05, 0x00}));
        byte[] huella = tlv(0x30, concatenar(algoritmo, tlv(0x04, hash)));
        byte[] partes = concatenar(tlv(0x02, new byte[] {1}), huella);
        if (nonce != null) {
            partes = concatenar(partes, tlv(0x02, nonce.toByteArray()));
        }
        return tlv(0x30, concatenar(partes, new byte[] {0x01, 0x01, (byte) 0xFF}));
    }

    /** Lee la respuesta. IllegalArgumentException si no es un TimeStampResp concedido. */
    public static Token leer(byte[] respuesta) {
        try {
            Tlv resp = Tlv.leer(respuesta, 0, respuesta.length).exigir(0x30);
            if (resp.fin != respuesta.length) {
                throw new IllegalArgumentException("sobran bytes después de la respuesta");
            }
            List<Tlv> partes = resp.hijos();
            int estado = new BigInteger(partes.get(0).exigir(0x30).hijos().get(0).exigir(0x02).valor()).intValue();
            if (estado > 1 || partes.size() < 2) {
                throw new IllegalArgumentException("la TSA no concedió el sello (estado " + estado + ")");
            }
            List<Tlv> contenido = partes.get(1).exigir(0x30).hijos();
            if (!SIGNED_DATA.equals(oid(contenido.get(0)))) {
                throw new IllegalArgumentException("el token no es SignedData");
            }
            List<Tlv> firmado = contenido.get(1).exigir(0xA0).hijos().get(0).exigir(0x30).hijos();
            List<Tlv> encapsulado = firmado.get(2).exigir(0x30).hijos();
            if (!TST_INFO.equals(oid(encapsulado.get(0)))) {
                throw new IllegalArgumentException("el token no trae un TSTInfo");
            }
            byte[] tstInfo = encapsulado.get(1).exigir(0xA0).hijos().get(0).exigir(0x04).valor();
            List<X509Certificate> certificados = new ArrayList<>();
            Tlv firmantes = null;
            CertificateFactory fabrica = CertificateFactory.getInstance("X.509");
            for (Tlv t : firmado.subList(3, firmado.size())) {
                if (t.tag == 0xA0) {
                    for (Tlv c : t.hijos()) {
                        if (c.tag == 0x30) {
                            certificados.add((X509Certificate) fabrica.generateCertificate(new ByteArrayInputStream(c.completo())));
                        }
                    }
                } else if (t.tag == 0x31) {
                    firmantes = t;
                }
            }
            if (firmantes == null || firmantes.hijos().isEmpty()) {
                throw new IllegalArgumentException("el token no trae firmante");
            }

            List<Tlv> tst = Tlv.leer(tstInfo, 0, tstInfo.length).exigir(0x30).hijos();
            String politica = oid(tst.get(1));
            List<Tlv> imprint = tst.get(2).exigir(0x30).hijos();
            String algoritmo = oid(imprint.get(0).exigir(0x30).hijos().get(0));
            byte[] hash = imprint.get(1).exigir(0x04).valor();
            String serial = HexFormat.of().formatHex(tst.get(3).exigir(0x02).valor());
            Instant fecha = fecha(new String(tst.get(4).exigir(0x18).valor(), java.nio.charset.StandardCharsets.US_ASCII));
            BigInteger nonce = tst.subList(5, tst.size()).stream().filter(t -> t.tag == 0x02).findFirst()
                    .map(t -> new BigInteger(t.valor())).orElse(null);
            return new Token(estado, hash, algoritmo, serial, fecha, nonce, politica, tstInfo,
                    firmantes.hijos().get(0).completo(), certificados);
        } catch (IndexOutOfBoundsException | GeneralSecurityException e) {
            throw new IllegalArgumentException("la respuesta de la TSA no tiene la forma de RFC 3161", e);
        }
    }

    /**
     * Comprueba un token contra el hash que pedimos sellar. `nonce` null no lo compara (tokens ya guardados);
     * `raiz` null no comprueba la cadena de certificados.
     */
    public static Comprobacion comprobar(byte[] respuesta, byte[] hashEsperado, BigInteger nonce, X509Certificate raiz) {
        Token t = leer(respuesta);
        boolean hash = SHA256.equals(t.algoritmo()) && Arrays.equals(t.hash(), hashEsperado);
        Boolean nonceOk = nonce == null ? null : nonce.equals(t.nonce());
        List<String> notas = new ArrayList<>();
        if (!hash) {
            notas.add("el token no sella nuestro hash");
        }
        X509Certificate firmante = null;
        Boolean firma = null;
        try {
            firmante = firmante(t);
            firma = firmante != null;
            if (firmante == null) {
                notas.add(t.certificados().isEmpty() ? "el token no incluye el certificado de la TSA"
                        : "la firma no cuadra con ningún certificado del token");
                firma = t.certificados().isEmpty() ? null : false;
            }
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            firma = false;
            notas.add("firma inválida: " + e.getMessage());
        }
        Boolean cadena = null;
        if (firmante != null && raiz != null) {
            cadena = cadena(firmante, t, raiz);
            if (!cadena) {
                notas.add("el certificado no lleva a la raíz configurada");
            }
        } else if (firmante != null) {
            notas.add("sin raíz de confianza configurada: verificar la cadena con openssl ts -verify");
        }
        return new Comprobacion(hash, nonceOk, firma, cadena, t.fecha(), t.serial(), t.politica(),
                firmante == null ? null : firmante.getSubjectX500Principal().getName(), String.join("; ", notas));
    }

    /** El certificado cuya llave verifica la firma, o null. Excepción si el token está mal firmado. */
    private static X509Certificate firmante(Token t) throws GeneralSecurityException {
        List<Tlv> si = Tlv.leer(t.signerInfo(), 0, t.signerInfo().length).exigir(0x30).hijos();
        String digest = DIGESTS.get(oid(si.get(2).exigir(0x30).hijos().get(0)));
        Tlv atributos = si.get(3);
        if (digest == null || atributos.tag != 0xA0) {
            throw new IllegalArgumentException("firmante sin atributos firmados o con un hash desconocido");
        }
        byte[] esperado = MessageDigest.getInstance(digest).digest(t.tstInfo());
        boolean digestOk = atributos.hijos().stream()
                .filter(a -> MESSAGE_DIGEST.equals(oid(a.hijos().get(0))))
                .anyMatch(a -> Arrays.equals(a.hijos().get(1).hijos().get(0).valor(), esperado));
        if (!digestOk) {
            throw new IllegalArgumentException("el messageDigest firmado no es el del TSTInfo");
        }
        String algoritmoFirma = oid(si.get(4).exigir(0x30).hijos().get(0));
        String nombre = FIRMAS.containsKey(algoritmoFirma) ? FIRMAS.get(algoritmoFirma)
                : LLAVES.containsKey(algoritmoFirma) ? digest.replace("-", "") + "with" + LLAVES.get(algoritmoFirma) : null;
        if (nombre == null) {
            throw new IllegalArgumentException("algoritmo de firma no soportado: " + algoritmoFirma);
        }
        // Se firma el SET de atributos: el mismo contenido con la etiqueta SET (0x31) en vez de [0].
        byte[] firmado = atributos.completo();
        firmado[0] = 0x31;
        byte[] valorFirma = si.get(5).exigir(0x04).valor();
        for (X509Certificate c : t.certificados()) {
            Signature s = Signature.getInstance(nombre);
            s.initVerify(c.getPublicKey());
            s.update(firmado);
            if (s.verify(valorFirma)) {
                List<String> usos = c.getExtendedKeyUsage();
                if (usos == null || !usos.contains(TIME_STAMPING)) {
                    throw new IllegalArgumentException("el certificado no es de sellado de tiempo");
                }
                c.checkValidity(Date.from(t.fecha()));
                return c;
            }
        }
        return null;
    }

    private static boolean cadena(X509Certificate firmante, Token t, X509Certificate raiz) {
        try {
            List<X509Certificate> camino = new ArrayList<>();
            camino.add(firmante);
            t.certificados().stream().filter(c -> c != firmante && !c.equals(raiz)).forEach(camino::add);
            PKIXParameters parametros = new PKIXParameters(Set.of(new TrustAnchor(raiz, null)));
            parametros.setRevocationEnabled(false);
            parametros.setDate(Date.from(t.fecha()));
            CertPathValidator.getInstance("PKIX").validate(
                    CertificateFactory.getInstance("X.509").generateCertPath(camino), parametros);
            return true;
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    /** GeneralizedTime: AAAAMMDDhhmmss[.fff]Z. */
    static Instant fecha(String texto) {
        if (!texto.endsWith("Z") || texto.length() < 15) {
            throw new IllegalArgumentException("fecha del sello sin zona UTC: " + texto);
        }
        Instant base = LocalDateTime.parse(texto.substring(0, 14), DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                .toInstant(ZoneOffset.UTC);
        String fraccion = texto.substring(14, texto.length() - 1);
        if (fraccion.isEmpty()) {
            return base;
        }
        if (fraccion.charAt(0) != '.' && fraccion.charAt(0) != ',') {
            throw new IllegalArgumentException("fecha del sello inválida: " + texto);
        }
        String digitos = (fraccion.substring(1) + "000000000").substring(0, 9);
        return base.plusNanos(Long.parseLong(digitos));
    }

    // --- DER mínimo ---

    private static String oid(Tlv t) {
        byte[] b = t.exigir(0x06).valor();
        StringBuilder s = new StringBuilder();
        long valor = 0;
        boolean primero = true;
        for (byte x : b) {
            valor = (valor << 7) | (x & 0x7F);
            if ((x & 0x80) == 0) {
                if (primero) {
                    long a = Math.min(valor / 40, 2);
                    s.append(a).append('.').append(valor - a * 40);
                    primero = false;
                } else {
                    s.append('.').append(valor);
                }
                valor = 0;
            }
        }
        return s.toString();
    }

    private static byte[] oid(String punteado) {
        String[] p = punteado.split("\\.");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        base128(out, Long.parseLong(p[0]) * 40 + Long.parseLong(p[1]));
        for (int i = 2; i < p.length; i++) {
            base128(out, Long.parseLong(p[i]));
        }
        return tlv(0x06, out.toByteArray());
    }

    private static void base128(ByteArrayOutputStream out, long v) {
        int grupos = Math.max(1, (64 - Long.numberOfLeadingZeros(v) + 6) / 7);
        for (int i = grupos - 1; i >= 0; i--) {
            out.write((int) ((v >>> (7 * i)) & 0x7F) | (i > 0 ? 0x80 : 0));
        }
    }

    static byte[] tlv(int tag, byte[] valor) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int n = valor.length;
        if (n < 0x80) {
            out.write(n);
        } else {
            byte[] largo = BigInteger.valueOf(n).toByteArray();
            int inicio = largo[0] == 0 ? 1 : 0;
            out.write(0x80 | (largo.length - inicio));
            out.write(largo, inicio, largo.length - inicio);
        }
        out.writeBytes(valor);
        return out.toByteArray();
    }

    private static byte[] concatenar(byte[]... partes) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : partes) {
            out.writeBytes(p);
        }
        return out.toByteArray();
    }

    /** Un elemento DER: etiqueta de un byte y largo definido. */
    private record Tlv(byte[] fuente, int tag, int inicio, int cuerpo, int fin) {

        static Tlv leer(byte[] b, int pos, int limite) {
            if (pos + 2 > limite) {
                throw new IllegalArgumentException("DER truncado");
            }
            int tag = b[pos] & 0xFF;
            if ((tag & 0x1F) == 0x1F) {
                throw new IllegalArgumentException("etiqueta DER larga no soportada");
            }
            int largo = b[pos + 1] & 0xFF;
            int cuerpo = pos + 2;
            if (largo == 0x80) {
                throw new IllegalArgumentException("largo indefinido (BER) no soportado");
            }
            if (largo > 0x80) {
                int n = largo & 0x7F;
                if (n > 3 || cuerpo + n > limite) {
                    throw new IllegalArgumentException("largo DER inválido");
                }
                largo = 0;
                for (int i = 0; i < n; i++) {
                    largo = (largo << 8) | (b[cuerpo + i] & 0xFF);
                }
                cuerpo += n;
            }
            if (cuerpo + largo > limite) {
                throw new IllegalArgumentException("DER truncado");
            }
            return new Tlv(b, tag, pos, cuerpo, cuerpo + largo);
        }

        Tlv exigir(int esperado) {
            if (tag != esperado) {
                throw new IllegalArgumentException("se esperaba la etiqueta 0x%02x y llegó 0x%02x".formatted(esperado, tag));
            }
            return this;
        }

        List<Tlv> hijos() {
            List<Tlv> hijos = new ArrayList<>();
            int pos = cuerpo;
            while (pos < fin) {
                Tlv h = leer(fuente, pos, fin);
                hijos.add(h);
                pos = h.fin;
            }
            return hijos;
        }

        byte[] valor() {
            return Arrays.copyOfRange(fuente, cuerpo, fin);
        }

        byte[] completo() {
            return Arrays.copyOfRange(fuente, inicio, fin);
        }
    }
}
