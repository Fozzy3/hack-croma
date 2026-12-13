package com.hackcroma.shared;

import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.EstadoActual;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Lo común a todo movimiento de la emergencia: el candado, el sello en la cadena
 * y las alertas. Se llama siempre dentro de la transacción del servicio.
 *
 * ponytail: un candado para toda la emergencia; uno por rubro si algún día pesa.
 */
@Component
public class Movimientos implements EstadoActual {

    /** Cien billones de pesos: holgado para la emergencia y sin riesgo de desbordar al calcular. */
    public static final long VALOR_MAXIMO = 100_000_000_000_000L;

    /** Los únicos que existen. Sin esto, «Coordinador» pasaría por alguien distinto de «coordinador». */
    private static final List<String> ROLES = List.of("coordinador", "ordenador", "supervisor", "tesorero");

    private static final int TEXTO_MAXIMO = 500;

    private final JdbcTemplate jdbc;
    private final LedgerService ledger;
    private final String llave;

    /** La llave es la de las demás huellas (`LLAMADAS_SAL_TELEFONO`): si se cambia, la misma persona da otra huella. */
    Movimientos(JdbcTemplate jdbc, LedgerService ledger, @Value("${llamadas.telefono.sal:}") String llave) {
        this.jdbc = jdbc;
        this.ledger = ledger;
        this.llave = llave.isBlank() ? "solo-para-desarrollo-cambiar" : llave;
    }

    public void bloquear() {
        jdbc.queryForObject("SELECT id FROM emergencia WHERE id = 1 FOR UPDATE", Integer.class);
    }

    /** Siempre después del último cambio: el bloque guarda cómo quedaron los datos. */
    public void sellar(String rol, String detalle) {
        if (!ROLES.contains(rol)) {
            throw new IllegalArgumentException("el rol debe ser coordinador, ordenador, supervisor o tesorero");
        }
        String quien = Identidad.actual().map(q -> " | quien " + Identidad.huella(q, llave)).orElse("");
        ledger.append(detalle + " | rol " + rol + quien + " | estado " + huella());
    }

    /**
     * Columnas explícitas, para que una migración que agregue otras no cambie la huella. Una columna
     * nueva solo suma texto cuando no tiene su valor de siempre: así lo ya sellado sigue íntegro.
     * ponytail: recorre todas las filas en cada movimiento; huella incremental si pasan de decenas de miles.
     */
    @Override
    public String huella() {
        return jdbc.queryForObject("""
                SELECT COALESCE(left(encode(sha256(convert_to(string_agg(fila, E'\\n' ORDER BY tabla, id), 'UTF8')), 'hex'), 32), 'vacío')
                FROM (
                    SELECT 1 AS tabla, id, row(id, nombre, tipo)::text AS fila FROM actor
                    UNION ALL SELECT 2, id, row(id, actor_id, valor, respaldo, vigente)::text
                                              || CASE WHEN verificado THEN '' ELSE ' sin verificar' END FROM compromiso
                    UNION ALL SELECT 3, id, row(id, nombre, porcentaje_pb, ciiu)::text FROM rubro
                    UNION ALL SELECT 4, id, row(id, nit, razon_social, fecha_creacion, ciiu, direccion, contratos_previos,
                                                beneficiarios, antecedentes, inscrito_en, monto_maximo, estado)::text FROM proveedor
                    UNION ALL SELECT 5, id, row(id, actor_id, rubro_id, proveedor_id, proveedor, municipio, item, unidad, cantidad,
                                                precio_unitario, valor, acto, precio_referencia, rol, estado, regla, faltante)::text FROM asignacion
                    UNION ALL SELECT 6, id, row(id, asignacion_id, numero, cufe, fecha, cantidad, precio_unitario, total,
                                                maquinas, dias, estado, regla, faltante)::text FROM factura
                    UNION ALL SELECT 7, id, row(id, factura_id, recibe, fecha, cantidad, soporte, rol)::text FROM recibido
                    UNION ALL SELECT 8, id, row(id, tipo, proveedor_id, asignacion_id, factura_id, evidencia, estado, justificacion)::text FROM alerta
                    UNION ALL SELECT 9, id, row(id, factura_id, simulada, respuesta, rol)::text FROM llamada
                    UNION ALL SELECT 10, proveedor_id, row(proveedor_id, fuente, contratos, matricula, multas, misma_direccion, corte)::text
                              FROM verificacion_proveedor
                    UNION ALL SELECT 11, factura_id, row(factura_id, dian, secop)::text FROM verificacion_factura
                ) filas""", String.class);
    }

    public long insertar(String siDuplicado, String sql, Object... args) {
        try {
            return jdbc.queryForObject(sql, Long.class, args);
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException(siDuplicado, e);
        }
    }

    /** `sobre` es proveedor, asignacion o factura. La cadena guarda el tipo, no la evidencia. */
    public void alertar(String sobre, long id, String tipo, String evidencia, String rol) {
        // `sobre` se pega a la sentencia (no puede ir como `?`): solo los tres que existen.
        long alerta = insertar(null, "INSERT INTO alerta (tipo, " + ListaBlanca.de(sobre, "proveedor", "asignacion", "factura")
                + "_id, evidencia) VALUES (?, ?, ?) RETURNING id",
                tipo, id, evidencia);
        sellar(rol, "alerta #%d abierta | %s | %s #%d".formatted(alerta, tipo, sobre, id));
    }

    public static String texto(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("falta " + campo);
        }
        String limpio = valor.strip();
        if (limpio.length() > TEXTO_MAXIMO || limpio.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("%s pasa de %d caracteres o trae caracteres no válidos".formatted(campo, TEXTO_MAXIMO));
        }
        return limpio;
    }

    public static long multiplicar(long cantidad, long precio) {
        if (cantidad <= 0 || precio <= 0 || cantidad > VALOR_MAXIMO / precio) {
            throw new IllegalArgumentException("la cantidad y el precio deben ser mayores que cero y razonables");
        }
        return cantidad * precio;
    }

    public static LocalDate hoy() {
        return LocalDate.now(ZoneId.of("America/Bogota"));
    }

    public static LocalDate pasada(LocalDate fecha, String campo) {
        if (fecha == null || fecha.isAfter(hoy())) {
            throw new IllegalArgumentException(campo + " falta o está en el futuro");
        }
        return fecha;
    }

    /** Para mostrar a personas: 1.500.000. */
    public static String pesos(long valor) {
        return "$ " + String.format(java.util.Locale.of("es", "CO"), "%,d", valor);
    }
}
