package com.hackcroma.shared.web;

import com.hackcroma.alertas.application.IntentosBloqueados;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.shared.modo.ModoDatos;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Un solo formato de error para todos los módulos: `{"error": "...", "codigo": "..."}`.
 * Sin esto cada módulo inventa el suyo y el front termina con tres parsers.
 */
@RestControllerAdvice
public class ApiErrorHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiErrorHandler.class);

    /** `/facturas/{id}/pagar` o `/facturas/{id}/recibido`: el bloqueo cayó sobre esa factura. */
    private static final Pattern FACTURA = Pattern.compile("/facturas/(\\d+)/");

    /**
     * El radar de intentos frenados. Por campo y opcional: las pruebas arman el manejador a mano y no lo traen.
     * Es el único punto donde se cuentan los bloqueos: toda regla incumplida termina aquí como 409.
     */
    @Autowired(required = false)
    private IntentosBloqueados intentos;

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> badRequest(IllegalArgumentException e) {
        return CodigoError.DATOS_INVALIDOS.respuesta(e.getMessage());
    }

    /** `regla` y `faltante` explican el bloqueo; van también sueltos porque la página ya los lee así. */
    @ExceptionHandler(ReglaIncumplida.class)
    public ResponseEntity<Map<String, Object>> regla(ReglaIncumplida e, HttpServletRequest pedido) {
        contar(e, pedido);
        CodigoError codigo = CodigoError.deRegla(e.regla());
        Map<String, Object> cuerpo = codigo.cuerpo(e.getMessage());
        cuerpo.put("details", Map.of("regla", e.regla(), "faltante", e.faltante()));
        cuerpo.put("regla", e.regla());
        cuerpo.put("faltante", e.faltante());
        return ResponseEntity.status(codigo.http).body(cuerpo);
    }

    /** Nunca cambia la respuesta: si el radar falla, el 409 sale igual. */
    private void contar(ReglaIncumplida e, HttpServletRequest pedido) {
        if (intentos == null) {
            return;
        }
        try {
            String entidad = e.entidad();
            Long id = e.entidadId();
            Matcher m = pedido == null ? null : FACTURA.matcher(pedido.getRequestURI());
            if (entidad == null && m != null && m.find()) {
                entidad = "factura";
                id = Long.parseLong(m.group(1));
            }
            intentos.bloqueo(e.regla(), e.faltante(), entidad, id);
        } catch (RuntimeException falla) {
            log.warn("no se pudo contar el intento bloqueado", falla);
        }
    }

    /** Con MODO_DATOS=real no se carga nada inventado: la demo vive en otra instancia. */
    @ExceptionHandler(ModoDatos.SoloEnDemo.class)
    public ResponseEntity<Map<String, Object>> soloEnDemo(ModoDatos.SoloEnDemo e) {
        return CodigoError.SOLO_EN_DEMO.respuesta(e.getMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class})
    public ResponseEntity<Map<String, Object>> unreadable(Exception e) {
        return CodigoError.DATOS_INVALIDOS.respuesta("faltan datos o tienen un formato inválido");
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, Object>> missingHeader(MissingRequestHeaderException e) {
        return CodigoError.DATOS_INVALIDOS.respuesta("falta el encabezado " + e.getHeaderName());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> conflict(IllegalStateException e) {
        // Módulo apagado o mal configurado (ej: falta DEEPINFRA_API_KEY).
        return CodigoError.SERVICIO_NO_DISPONIBLE.respuesta(e.getMessage());
    }

    /** Incluye no poder abrir la transacción y pasar mucho tiempo esperando el candado. */
    @ExceptionHandler({DataAccessResourceFailureException.class, QueryTimeoutException.class,
            PessimisticLockingFailureException.class, TransactionException.class})
    public ResponseEntity<Map<String, Object>> sinBase(RuntimeException e) {
        log.warn("la base no respondió", e);
        return CodigoError.BASE_NO_DISPONIBLE.respuesta("la base de datos no responde; intenta de nuevo");
    }

    /** 55P03: venció lock_timeout. Spring no lo reconoce como espera por un candado. */
    @ExceptionHandler(UncategorizedSQLException.class)
    public ResponseEntity<Map<String, Object>> sql(UncategorizedSQLException e) throws Exception {
        return "55P03".equals(e.getSQLException().getSQLState()) ? sinBase(e) : resto(e);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> status(ResponseStatusException e) {
        int http = e.getStatusCode().value();
        return ResponseEntity.status(http).body(CodigoError.deEstado(http).cuerpo(e.getReason()));
    }

    /** Lo demás: rutas y métodos que no existen, o una falla nuestra, que se registra y no se le cuenta al cliente. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> resto(Exception e) throws Exception {
        if (e instanceof IOException) {
            throw e;   // el cliente se fue: no hay a quién responder
        }
        if (e instanceof ErrorResponse r) {
            int http = r.getStatusCode().value();
            return ResponseEntity.status(http).headers(r.getHeaders()).body(CodigoError.deEstado(http).cuerpo(null));
        }
        log.error("falla inesperada", e);
        return CodigoError.ERROR_INTERNO.respuesta(null);
    }
}
