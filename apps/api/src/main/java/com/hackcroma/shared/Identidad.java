package com.hackcroma.shared;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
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

    private Identidad() {
    }

    public static Optional<String> actual() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos)) {
            return Optional.empty();
        }
        return de(atributos.getRequest());
    }

    static Optional<String> de(HttpServletRequest pedido) {
        String valor = pedido.getHeader("Remote-User");
        if (valor == null) {
            return Optional.empty();
        }
        String limpio = valor.strip().toLowerCase(Locale.ROOT);
        return DEMO.equals(limpio) || CORREO.matcher(limpio).matches() || TELEGRAM.matcher(limpio).matches()
                ? Optional.of(limpio) : Optional.empty();
    }
}
