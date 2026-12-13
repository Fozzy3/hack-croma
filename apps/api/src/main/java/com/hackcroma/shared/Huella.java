package com.hackcroma.shared;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Huellas SHA-256 de datos de personas (documento del representante legal o de un socio, teléfono). Sirven para saber
 * si dos empresas comparten a alguien sin mostrar ni guardar el dato (docs/legal.md). La huella tampoco se muestra:
 * la de un número de diez dígitos se puede revertir probando todos.
 */
public final class Huella {

    private static final String HEX = "[0-9a-f]{64}";

    private Huella() {
    }

    /**
     * Documento sin puntos, guiones ni espacios, en mayúsculas. Si ya llega una huella de 64 hex se usa tal cual (así la
     * manda el navegador). Null si no hay documento. Es la misma regla de la cuarta señal de colusión.
     */
    public static String documento(String documento) {
        if (documento == null || documento.isBlank()) {
            return null;
        }
        String limpio = documento.strip().toLowerCase(Locale.ROOT);
        if (limpio.matches(HEX)) {
            return limpio;
        }
        String normalizado = documento.replaceAll("[^0-9A-Za-z]", "").toUpperCase(Locale.ROOT);
        return normalizado.isEmpty() ? null : sha256(normalizado);
    }

    /**
     * Teléfono: solo dígitos, sin el indicativo 57 del país; se comparan los últimos diez. Null si quedan menos de siete
     * dígitos (no es un teléfono). Una huella de 64 hex se usa tal cual. Lleva prefijo para que nunca coincida con la huella de un documento.
     */
    public static String telefono(String telefono) {
        if (telefono == null) {
            return null;
        }
        if (telefono.matches(HEX)) {
            return telefono;
        }
        String digitos = telefono.replaceAll("\\D", "");
        if (digitos.startsWith("57") && digitos.length() == 12) {
            digitos = digitos.substring(2);
        }
        if (digitos.length() < 7) {
            return null;
        }
        if (digitos.length() > 10) {
            digitos = digitos.substring(digitos.length() - 10);
        }
        return sha256("tel:" + digitos);
    }

    public static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
