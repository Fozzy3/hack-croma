package com.hackcroma.shared.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Un POST con `Idempotency-Key` se ejecuta una sola vez: el reintento recibe la misma
 * respuesta, también si fue un bloqueo. Quien llama genera la llave una vez por intento.
 *
 * Si la API se cae a mitad, la llave queda en curso y responde 409 siempre: no se sabe si
 * alcanzó a guardar, así que hay que mirar antes de repetir con otra llave.
 *
 * ponytail: las llaves no se borran; un DELETE por `creada_en` cuando la tabla pese.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 40)
public class IdempotenciaFilter extends OncePerRequestFilter {

    private final JdbcTemplate jdbc;

    public IdempotenciaFilter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * `/ai` responde por partes: guardarla la retendría hasta el final. `/asistente` solo lee: repetirlo
     * no duplica nada, y una respuesta guardada sería una foto vieja de los datos.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest r) {
        return !"POST".equals(r.getMethod()) || r.getHeader("Idempotency-Key") == null || r.getRequestURI().startsWith("/ai/")
                || r.getRequestURI().startsWith("/asistente");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String llave = request.getHeader("Idempotency-Key");
        if (!llave.matches("[A-Za-z0-9_-]{8,100}")) {
            CodigoError.DATOS_INVALIDOS.escribir(response, "la Idempotency-Key va de 8 a 100 letras, números o guiones");
            return;
        }
        byte[] cuerpo = request.getInputStream().readAllBytes();   // LimitesFilter ya acotó el tamaño
        String huella = huella(request.getRequestURI() + "\n" + request.getHeader("X-Rol") + "\n", cuerpo);
        try {
            if (jdbc.update("INSERT INTO idempotencia (llave, huella) VALUES (?, ?) ON CONFLICT DO NOTHING", llave, huella) == 0) {
                repetir(llave, huella, response);
                return;
            }
        } catch (DataAccessException e) {
            CodigoError.BASE_NO_DISPONIBLE.escribir(response, "la base de datos no responde; intenta de nuevo");
            return;
        }
        ContentCachingResponseWrapper copia = new ContentCachingResponseWrapper(response);
        boolean guardada = false;
        try {
            chain.doFilter(new ConCuerpo(request, cuerpo), copia);
            if (copia.getStatus() < 500) {
                jdbc.update("UPDATE idempotencia SET estado = ?, cuerpo = ? WHERE llave = ?", copia.getStatus(),
                        new String(copia.getContentAsByteArray(), StandardCharsets.UTF_8), llave);
                guardada = true;
            }
        } finally {
            if (!guardada && copia.getStatus() >= 500) {
                soltar(llave);
            }
            copia.copyBodyToResponse();
        }
    }

    /** La operación se deshizo: se puede reintentar con la misma llave. Sin base queda en curso, que es lo prudente. */
    private void soltar(String llave) {
        try {
            jdbc.update("DELETE FROM idempotencia WHERE llave = ?", llave);
        } catch (DataAccessException e) {
            logger.warn("no se pudo soltar la llave de idempotencia", e);
        }
    }

    private void repetir(String llave, String huella, HttpServletResponse response) throws IOException {
        List<Map<String, Object>> filas = jdbc.queryForList("SELECT huella, estado, cuerpo FROM idempotencia WHERE llave = ?", llave);
        if (filas.isEmpty() || filas.getFirst().get("huella").equals(huella) && filas.getFirst().get("estado") == null) {
            CodigoError.OPERACION_EN_CURSO.escribir(response, "esa operación sigue en curso; revisa si quedó registrada antes de repetirla");
            return;
        }
        Map<String, Object> previa = filas.getFirst();
        if (!previa.get("huella").equals(huella)) {
            CodigoError.LLAVE_REUTILIZADA.escribir(response, "esa Idempotency-Key ya se usó con otros datos");
            return;
        }
        response.setStatus((Integer) previa.get("estado"));
        response.setHeader("Idempotent-Replayed", "true");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getOutputStream().write(((String) previa.get("cuerpo")).getBytes(StandardCharsets.UTF_8));
    }

    private static String huella(String inicio, byte[] cuerpo) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(inicio.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(sha.digest(cuerpo));
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }

    /** El cuerpo solo se puede leer una vez: aquí se le vuelve a ofrecer al controlador. */
    private static final class ConCuerpo extends HttpServletRequestWrapper {

        private final ByteArrayInputStream datos;

        ConCuerpo(HttpServletRequest request, byte[] cuerpo) {
            super(request);
            this.datos = new ByteArrayInputStream(cuerpo);
        }

        @Override
        public ServletInputStream getInputStream() {
            return new ServletInputStream() {
                @Override
                public int read() {
                    return datos.read();
                }

                @Override
                public int read(byte[] b, int desde, int largo) {
                    return datos.read(b, desde, largo);
                }

                @Override
                public boolean isFinished() {
                    return datos.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener listener) {
                    throw new UnsupportedOperationException();
                }
            };
        }
    }
}
