package com.hackcroma.llamadas.domain;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Para saber si el mismo teléfono es el contacto de varias familias sin guardar el número: se compara el
 * HMAC-SHA256 del número normalizado, con una llave que no está en la base (`LLAMADAS_SAL_TELEFONO`). Sin
 * la llave, la huella no se puede revertir probando los diez millones de celulares de un operador.
 */
public final class TelefonoSeudonimo {

    private final byte[] llave;

    public TelefonoSeudonimo(String llave) {
        if (llave == null || llave.isBlank()) {
            throw new IllegalArgumentException("falta la llave para la huella de teléfonos (LLAMADAS_SAL_TELEFONO)");
        }
        this.llave = llave.strip().getBytes(StandardCharsets.UTF_8);
    }

    /** Solo dígitos, con indicativo: «+57 300 123 4567», «3001234567» y «573001234567» dan lo mismo. */
    public static String normalizar(String telefono) {
        String digitos = telefono == null ? "" : telefono.replaceAll("[^0-9]", "");
        if (digitos.length() == 10 && digitos.startsWith("3")) {
            digitos = "57" + digitos;   // celular colombiano sin indicativo
        }
        if (digitos.length() < 8 || digitos.length() > 15) {
            throw new IllegalArgumentException("el teléfono no parece un número válido");
        }
        return digitos;
    }

    public String huella(String telefono) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(llave, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(normalizar(telefono).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
