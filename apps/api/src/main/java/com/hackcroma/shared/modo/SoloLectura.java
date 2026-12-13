package com.hackcroma.shared.modo;

import com.hackcroma.shared.Identidad;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Con datos reales, cualquiera con Google entra a mirar, pero solo escriben los correos de `ESCRITORES_EMAILS`.
 * El rol se elige en la página, así que sin esto cualquier cuenta podría registrar y aprobarse a sí misma.
 * No aplica a la demo, ni sin identidad (en local o en llamadas internas), ni a la demo de Telegram.
 */
@Component
public class SoloLectura {

    private final ModoDatos modo;
    private final Set<String> escritores;

    public SoloLectura(ModoDatos modo, @Value("${kupo.escritores:}") String csv) {
        this.modo = modo;
        this.escritores = Arrays.stream((csv == null ? "" : csv).split(","))
                .map(c -> c.strip().toLowerCase(Locale.ROOT)).filter(c -> !c.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    public boolean para(HttpServletRequest pedido) {
        return para(Identidad.de(pedido));
    }

    public boolean actual() {
        return para(Identidad.actual());
    }

    private boolean para(Optional<String> quien) {
        if (!modo.real() || quien.isEmpty() || Identidad.DEMO.equals(quien.get())) {
            return false;
        }
        return !escritores.contains(quien.get());
    }
}
