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
 * Tamaño máximo del cuerpo y peticiones por minuto de cada IP, en `/ai`, `/asistente`, `/rendicion` y en las
 * escrituras. El asistente gasta créditos como `/ai`: cuenta en el mismo límite, menos su
 * `GET /asistente/config`, que es una lectura.
 *
 * ponytail: cuenta en memoria y por minuto fijo. Con varias copias de la API, contar en Postgres.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class LimitesFilter extends OncePerRequestFilter {

    static final int CUERPO_MAXIMO = 1_000_000;
    /** La nota de voz del asistente. El controlador vuelve a medirla. */
    static final String AUDIO = "/asistente/voz/texto";
    static final int AUDIO_MAXIMO = 2 * 1024 * 1024;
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
        boolean audio = AUDIO.equals(request.getRequestURI());
        if (request.getContentLengthLong() > (audio ? AUDIO_MAXIMO : CUERPO_MAXIMO)) {
            CodigoError.PETICION_MUY_GRANDE.escribir(response, audio ? "el audio pasa de 2 MB" : "el archivo o los datos pasan de 1 MB");
            return;
        }
        // Los navegadores siempre declaran el tamaño. Sin él habría que leer el cuerpo para saberlo.
        if (request.getHeader("Transfer-Encoding") != null) {
            CodigoError.TAMANO_SIN_DECLARAR.escribir(response, "la petición debe declarar su tamaño");
            return;
        }
        String ruta = request.getRequestURI();
        boolean esIa = ruta.startsWith("/ai/")
                || (ruta.equals("/asistente") || ruta.startsWith("/asistente/")) && "POST".equals(request.getMethod())
                // La rendición puede llamar al modelo y a ElevenLabs aunque sea un GET; su audio ya generado no.
                || ruta.startsWith("/rendicion/") && !ruta.startsWith("/rendicion/audio/");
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
