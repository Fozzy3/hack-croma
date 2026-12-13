package com.hackcroma.shared;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Quién hace la petición, según el proxy. Caddy borra el `Remote-User` que mande el navegador y lo
 * escribe con el correo de la sesión de Google, o con `demo`. La API no publica puertos: solo le llega
 * lo que pasa por ese Caddy. En local no hay proxy y no hay identidad. El bot de Telegram corre en la
 * red interna, llama directo a la API y pone `telegram:<id>`.
 */
public final class Identidad {

    public static final String DEMO = "demo";
    private static final Pattern TELEGRAM = Pattern.compile("telegram:[0-9]{1,20}");
    private static final Pattern CORREO = Pattern.compile("[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,190}\\.[A-Za-z]{2,24}");

    /** Lo que sellaban los bloques de antes: el correo o el id de Telegram, tal cual. */
    private static final Pattern EN_BLOQUE = Pattern.compile("\\| quien (?!demo\\b|persona:)[^|]+");

    private Identidad() {
    }

    public static Optional<String> actual() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos)) {
            return Optional.empty();
        }
        return de(atributos.getRequest());
    }

    /** Para la auditoría, que es pública: la misma persona da la misma huella, y sin la llave no se llega al correo. */
    static String huella(String quien, String llave) {
        if (DEMO.equals(quien)) {
            return DEMO;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(llave.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return "persona:" + HexFormat.of().formatHex(mac.doFinal(quien.getBytes(StandardCharsets.UTF_8)), 0, 8);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** El texto de un bloque viejo, sin el correo. El hash se calculó con el original, que sigue en la base. */
    public static String tapar(String contenido) {
        return EN_BLOQUE.matcher(contenido).replaceAll("| quien [persona tapada] ");
    }

    public static Optional<String> de(HttpServletRequest pedido) {
        String valor = pedido.getHeader("Remote-User");
        if (valor == null) {
            return Optional.empty();
        }
        String limpio = valor.strip().toLowerCase(Locale.ROOT);
        return DEMO.equals(limpio) || CORREO.matcher(limpio).matches() || TELEGRAM.matcher(limpio).matches()
                ? Optional.of(limpio) : Optional.empty();
    }
}
