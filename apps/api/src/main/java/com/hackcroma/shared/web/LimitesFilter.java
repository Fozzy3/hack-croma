package com.hackcroma.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Tamaño máximo del cuerpo y peticiones por minuto de cada IP, en `/ai` y en las escrituras.
 *
 * ponytail: cuenta en memoria y por minuto fijo. Con varias copias de la API, contar en Postgres.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class LimitesFilter extends OncePerRequestFilter {

    static final int CUERPO_MAXIMO = 1_000_000;
    private static final long MINUTO = Duration.ofMinutes(1).toNanos();

    private final int escrituras;
    private final int ia;
    private final Map<String, Integer> cuenta = new HashMap<>();
    private long inicio = System.nanoTime();

    public LimitesFilter(@Value("${app.limites.escrituras-por-minuto}") int escrituras,
                         @Value("${app.limites.ia-por-minuto}") int ia) {
        this.escrituras = escrituras;
        this.ia = ia;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > CUERPO_MAXIMO) {
            CodigoError.PETICION_MUY_GRANDE.escribir(response, "el archivo o los datos pasan de 1 MB");
            return;
        }
        // Los navegadores siempre declaran el tamaño. Sin él habría que leer el cuerpo para saberlo.
        if (request.getHeader("Transfer-Encoding") != null) {
            CodigoError.TAMANO_SIN_DECLARAR.escribir(response, "la petición debe declarar su tamaño");
            return;
        }
        boolean esIa = request.getRequestURI().startsWith("/ai/");
        boolean lectura = switch (request.getMethod()) {
            case "GET", "HEAD", "OPTIONS" -> true;
            default -> false;
        };
        if (!lectura || esIa && !"OPTIONS".equals(request.getMethod())) {
            long faltan = segundosDeEspera((esIa ? "ia " : "escritura ") + request.getRemoteAddr(), esIa ? ia : escrituras);
            if (faltan > 0) {
                response.setHeader("Retry-After", String.valueOf(faltan));
                CodigoError.DEMASIADAS_PETICIONES.escribir(response, "demasiadas peticiones; intenta en " + faltan + " segundos");
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private synchronized long segundosDeEspera(String quien, int maximo) {
        long ahora = System.nanoTime();
        if (ahora - inicio >= MINUTO) {
            cuenta.clear();
            inicio = ahora;
        }
        return cuenta.merge(quien, 1, Integer::sum) <= maximo ? 0 : 1 + Duration.ofNanos(MINUTO - (ahora - inicio)).toSeconds();
    }
}
