package com.hackcroma.shared.web;

import com.hackcroma.shared.modo.SoloLectura;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Corta las escrituras de quien está en solo lectura ({@link SoloLectura}) con 403 `solo_lectura`. Quedan abiertas
 * las rutas que no registran gasto: el asistente (solo lee), la confirmación ciudadana de entregas por QR y la
 * veeduría, que se protege con su propio token de servicio.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 25)
public class SoloLecturaFilter extends OncePerRequestFilter {

    private static final Set<String> LECTURAS = Set.of("GET", "HEAD", "OPTIONS");
    private static final List<String> ABIERTAS = List.of("/asistente", "/entregas/confirmar/", "/veeduria/");

    private final SoloLectura soloLectura;

    public SoloLecturaFilter(SoloLectura soloLectura) {
        this.soloLectura = soloLectura;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest pedido) {
        String ruta = pedido.getRequestURI();
        return LECTURAS.contains(pedido.getMethod()) || ABIERTAS.stream().anyMatch(ruta::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest pedido, HttpServletResponse respuesta, FilterChain cadena)
            throws ServletException, IOException {
        if (soloLectura.para(pedido)) {
            CodigoError.SOLO_LECTURA.escribir(respuesta, "con Google los datos reales son de solo lectura; para registrar, usa la demo");
            return;
        }
        cadena.doFilter(pedido, respuesta);
    }
}
