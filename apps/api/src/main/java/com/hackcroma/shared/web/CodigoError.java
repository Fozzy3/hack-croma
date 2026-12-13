package com.hackcroma.shared.web;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Catálogo de errores de la API. El front y la extensión deciden por `codigo`; el texto de
 * `error` es para mostrar y puede cambiar. Un código publicado no se renombra.
 */
public enum CodigoError {

    DATOS_INVALIDOS(400, "Falta un dato o no tiene el formato esperado"),
    TOKEN_INVALIDO(401, "Falta el encabezado X-Api-Token o no coincide"),
    SIN_SESION(401, "No hay sesión iniciada; lo responde el proxy antes de llegar a la API"),
    SIN_PERMISO(403, "El rol declarado no puede hacer esa operación"),
    NO_ENCONTRADO(404, "No existe la ruta o el registro"),
    METODO_NO_PERMITIDO(405, "La ruta existe, pero no con ese método"),
    OPERACION_EN_CURSO(409, "Otra petición con la misma Idempotency-Key sigue en curso"),
    TAMANO_SIN_DECLARAR(411, "La petición no declara su tamaño"),
    PETICION_MUY_GRANDE(413, "El cuerpo supera el tamaño máximo"),
    LLAVE_REUTILIZADA(422, "La Idempotency-Key ya se usó con otros datos"),
    DEMASIADAS_PETICIONES(429, "Se superó el límite por minuto; Retry-After dice cuántos segundos esperar"),
    ERROR_INTERNO(500, "Falla inesperada"),
    SERVICIO_NO_DISPONIBLE(503, "Un servicio externo no está configurado o no responde"),
    BASE_NO_DISPONIBLE(503, "La base de datos no responde"),

    TOPE_EXCEDIDO(409, "C1: el rubro no tiene cupo suficiente"),
    SALDO_INSUFICIENTE(409, "C2: el actor no tiene saldo en lo que comprometió"),
    PUNTOS_INSUFICIENTES(409, "C3: no hay puntos para mover o repartir"),
    TOPE_BAJO_LO_ASIGNADO(409, "C7: el rubro quedaría por debajo de lo ya asignado"),
    COMPROMISO_CONTRATADO(409, "C10: el actor ya contrató parte de lo que quiere retirar"),
    PROVEEDOR_NO_VALIDADO(409, "P1: el proveedor no está aprobado"),
    MAXIMO_DEL_PROVEEDOR(409, "P2: el proveedor supera su monto máximo"),
    URGENCIA_VENCIDA(409, "U1: la declaratoria no cubre contratación directa en esa fecha (Ley 1523 de 2012, art. 66)"),
    TOPE_DE_LA_FASE(409, "U2: supera el tope de una asignación directa en esta fase de la urgencia"),
    FALTA_JUSTIFICACION(409, "U3: desde la fase 2 de la urgencia la asignación directa necesita justificación"),
    REPUTACION_DEL_PROVEEDOR(409, "P3: la comunidad reportó problemas y el cupo máximo del proveedor bajó"),
    FACTURA_DUPLICADA(409, "F1: el CUFE ya está registrado"),
    FACTURA_SUPERA_CONTRATO(409, "F2: la factura supera lo que queda del contrato"),
    NIT_NO_COINCIDE(409, "F3: el NIT de la factura no es el del proveedor del contrato"),
    RECIBIDO_SIN_SEPARACION(409, "F4: quien pidió el gasto no confirma el recibido"),
    PAGO_CON_PENDIENTES(409, "F5: la factura tiene pendientes"),
    FACTURA_NO_EXISTE(409, "F6: la DIAN no tiene una factura con ese CUFE (simulado)"),
    FACTURA_ANULADA(409, "F7: la factura está anulada en la DIAN (simulado)"),
    FACTURA_ENDOSADA(409, "F8: la factura está endosada en RADIAN (evento 037); el pago le corresponde a otro"),
    FACTURA_CON_RECLAMO(409, "F9: la factura tiene un reclamo en RADIAN (evento 031)"),
    ENTREGA_FANTASMA(409, "F10: la comunidad reporta que la entrega no llegó; los pagos del proveedor esperan al supervisor"),
    REGLA_INCUMPLIDA(409, "Otra regla impide la operación"),
    SOLO_EN_DEMO(409, "La operación inventa datos y esta instancia sirve datos reales (MODO_DATOS=real)");

    public final int http;
    public final String descripcion;

    CodigoError(int http, String descripcion) {
        this.http = http;
        this.descripcion = descripcion;
    }

    public String codigo() {
        return name().toLowerCase(Locale.ROOT);
    }

    static CodigoError deRegla(String regla) {
        for (CodigoError c : values()) {
            if (c.descripcion.startsWith(regla + ":")) {
                return c;
            }
        }
        return REGLA_INCUMPLIDA;
    }

    static CodigoError deEstado(int http) {
        for (CodigoError c : values()) {
            if (c.http == http) {
                return c;
            }
        }
        return http < 500 ? DATOS_INVALIDOS : ERROR_INTERNO;
    }

    Map<String, Object> cuerpo(String mensaje) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("error", mensaje == null ? descripcion : mensaje);
        cuerpo.put("codigo", codigo());
        return cuerpo;
    }

    ResponseEntity<Map<String, Object>> respuesta(String mensaje) {
        return ResponseEntity.status(http).body(cuerpo(mensaje));
    }

    /** Para los filtros, que responden antes de llegar a Spring MVC. `mensaje` no lleva texto del cliente. */
    void escribir(HttpServletResponse r, String mensaje) throws IOException {
        r.setStatus(http);
        r.setContentType(MediaType.APPLICATION_JSON_VALUE);
        r.setCharacterEncoding("UTF-8");
        r.getWriter().write("{\"error\":\"%s\",\"codigo\":\"%s\"}".formatted(mensaje, codigo()));
    }
}
