package com.hackcroma.radar.domain;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * El token opaco del QR de una entrega: 128 bits en base32 (26 letras minúsculas y dígitos 2-7), que caben en un
 * enlace de Telegram (`?start=`, hasta 64 caracteres) y en una URL sin escapar nada.
 *
 * <p>No lleva ids ni datos: es HMAC-SHA256(secreto, semilla) recortado, con una semilla de 128 bits al azar. La base
 * guarda la semilla y el SHA-256 del token; sin el secreto, nadie rehace el token con lo que hay en la base. Con el
 * secreto, la API vuelve a imprimir el mismo QR cuantas veces haga falta.
 */
public final class TokenQr {

    private static final Pattern FORMATO = Pattern.compile("[a-z2-7]{26}");
    private static final char[] BASE32 = "abcdefghijklmnopqrstuvwxyz234567".toCharArray();
    private static final SecureRandom AZAR = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private TokenQr() {
    }

    public static String semilla() {
        byte[] b = new byte[16];
        AZAR.nextBytes(b);
        return HEX.formatHex(b);
    }

    /** 128 bits al azar con la misma forma de un token: claves y pases de un solo uso. */
    public static String azar() {
        byte[] b = new byte[16];
        AZAR.nextBytes(b);
        return base32(b);
    }

    public static String derivar(byte[] secreto, String semilla) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto, "HmacSHA256"));
            byte[] h = mac.doFinal(("entrega-qr|" + semilla).getBytes(StandardCharsets.UTF_8));
            return base32(java.util.Arrays.copyOf(h, 16));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("no hay HmacSHA256 en esta JVM", e);
        }
    }

    public static String sha256(String token) {
        try {
            return HEX.formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("no hay SHA-256 en esta JVM", e);
        }
    }

    /** En minúsculas si tiene la forma de un token; null si no (y entonces ni se consulta la base). */
    public static String normalizar(String token) {
        if (token == null) {
            return null;
        }
        String t = token.strip().toLowerCase(Locale.ROOT);
        return FORMATO.matcher(t).matches() ? t : null;
    }

    static String base32(byte[] datos) {
        StringBuilder s = new StringBuilder();
        int buffer = 0;
        int bits = 0;
        for (byte b : datos) {
            buffer = (buffer << 8) | (b & 0xFF);
            bits += 8;
            while (bits >= 5) {
                s.append(BASE32[(buffer >> (bits - 5)) & 31]);
                bits -= 5;
            }
        }
        if (bits > 0) {
            s.append(BASE32[(buffer << (5 - bits)) & 31]);
        }
        return s.toString();
    }
}
