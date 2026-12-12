package com.hackcroma.shared;

import com.hackcroma.blockchain.application.LedgerService;
import java.time.LocalDate;
import java.time.ZoneId;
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
public class Movimientos {

    /** Cien billones de pesos: holgado para la emergencia y sin riesgo de desbordar al calcular. */
    public static final long VALOR_MAXIMO = 100_000_000_000_000L;

    private final JdbcTemplate jdbc;
    private final LedgerService ledger;

    Movimientos(JdbcTemplate jdbc, LedgerService ledger) {
        this.jdbc = jdbc;
        this.ledger = ledger;
    }

    public void bloquear() {
        jdbc.queryForObject("SELECT id FROM emergencia WHERE id = 1 FOR UPDATE", Integer.class);
    }

    public void sellar(String rol, String detalle) {
        ledger.append(detalle + " | rol " + texto(rol, "el rol"));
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
        long alerta = insertar(null, "INSERT INTO alerta (tipo, " + sobre + "_id, evidencia) VALUES (?, ?, ?) RETURNING id",
                tipo, id, evidencia);
        sellar(rol, "alerta #%d abierta | %s | %s #%d".formatted(alerta, tipo, sobre, id));
    }

    public static String texto(String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("falta " + campo);
        }
        return valor.strip();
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
