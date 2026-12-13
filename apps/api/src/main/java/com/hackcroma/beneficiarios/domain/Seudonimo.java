package com.hackcroma.beneficiarios.domain;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * El hogar se identifica con HMAC-SHA256(sal compartida, cédula normalizada), en hex minúscula.
 * Lo calcula quien entrega (el navegador, ver `seudonimo.ts`); la API solo acepta el resultado.
 *
 * Es seudonimización, no anonimización: con la sal, las cédulas posibles se recorren en minutos.
 * Por eso el seudónimo sigue siendo dato personal (Ley 1581) y la sal no vive en el servidor.
 */
public final class Seudonimo {

    private static final Pattern HEX = Pattern.compile("^[0-9a-f]{64}$");

    private Seudonimo() {
    }

    /**
     * El mensaje no repite el valor: si alguien manda la cédula en claro, no queda en la respuesta
     * ni en ningún registro.
     */
    public static String exigir(String valor) {
        if (valor == null || !HEX.matcher(valor).matches()) {
            throw new IllegalArgumentException(
                    "el beneficiario debe llegar seudonimizado: HMAC-SHA256 en hex (64 caracteres), nunca la cédula");
        }
        return valor;
    }

    /** Solo dígitos: «1.020.304.050», «1020304050 » y «CC 1020304050» dan lo mismo. Igual que en la web. */
    public static String normalizar(String cedula) {
        String digitos = cedula == null ? "" : cedula.replaceAll("[^0-9]", "").replaceFirst("^0+(?=.)", "");
        if (digitos.length() < 3 || digitos.length() > 15) {
            throw new IllegalArgumentException("la cédula no tiene un número válido");
        }
        return digitos;
    }

    /** Para la demo sintética y las pruebas. En operación esto lo hace el navegador de quien entrega. */
    public static String calcular(String sal, String cedula) {
        if (sal == null || sal.isBlank()) {
            throw new IllegalArgumentException("falta la sal compartida");
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(sal.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(normalizar(cedula).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("la JVM no trae HmacSHA256", e);
        }
    }
}
