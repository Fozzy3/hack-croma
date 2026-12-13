package com.hackcroma.demo.application;

import com.hackcroma.demo.DemoModule;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Una emergencia de mentira para atacar sin tocar la de verdad.
 *
 * Todo corre en UNA transacción que siempre se revierte: se crea un esquema `simulacro_<azar>` con la misma estructura
 * que `public` (vacío, solo la fila de la emergencia), se pone primero en el `search_path` y los servicios de siempre
 * escriben ahí sin saberlo. Al terminar, el rollback borra el esquema, sus filas y su cadena. Aunque una sentencia se
 * escapara a `public`, también se revertiría: lo real no cambia nunca.
 *
 * Costo: mientras corre (menos de un segundo) tiene el candado de la cadena (pg_advisory_xact_lock), así que una
 * escritura real que llegue en ese instante espera a que termine.
 *
 * Postgres vuelve a analizar una sentencia preparada si cambió el search_path (desde 9.3), así que el caché de
 * sentencias del pool no apunta a las tablas reales. Igual se comprueba antes de empezar.
 */
@Component
@DemoModule
public class Simulacro {

    /**
     * Las que no son de la emergencia: el historial de Flyway, la tabla de PostGIS y lo que el agente atacante guarda
     * después de cada rollback (su resumen y su cola de propuestas).
     */
    private static final List<String> FUERA = List.of("flyway_schema_history", "spatial_ref_sys", "redteam_corrida",
            "redteam_propuesta");

    /** Si alguna de estas no quedó en el simulacro, no se corre nada. */
    private static final List<String> VIGILADAS = List.of("emergencia", "actor", "compromiso", "rubro", "proveedor",
            "asignacion", "factura", "recibido", "alerta", "llamada", "ledger_entries");

    private static final SecureRandom AZAR = new SecureRandom();

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public Simulacro(JdbcTemplate jdbc, PlatformTransactionManager transacciones) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transacciones);
    }

    /** Corre `trabajo` dentro del simulacro. `trabajo` recibe el nombre del esquema, por si lo quiere mostrar. */
    public <T> T correr(Function<String, T> trabajo) {
        return tx.execute(estado -> {
            // Pase lo que pase, nada queda: ni el esquema, ni las filas, ni los bloques.
            estado.setRollbackOnly();
            String esquema = preparar();
            return trabajo.apply(esquema);
        });
    }

    private String preparar() {
        String esquema = "simulacro_" + HexFormat.of().formatHex(bytes(6));
        jdbc.execute("CREATE SCHEMA " + esquema);
        List<String> tablas = jdbc.queryForList(
                "SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename", String.class);
        for (String tabla : tablas) {
            if (!FUERA.contains(tabla)) {
                // Columnas, valores por defecto, CHECK, índices (también los parciales) e identidad con su propia secuencia.
                jdbc.execute("CREATE TABLE %s.%s (LIKE public.%s INCLUDING ALL)".formatted(esquema, citar(tabla), citar(tabla)));
            }
        }
        jdbc.update("INSERT INTO " + esquema + ".emergencia SELECT * FROM public.emergencia");
        // Corte lejano: los proveedores del simulacro no heredan el monto máximo de los tardíos de la demo.
        jdbc.update("UPDATE " + esquema + ".emergencia SET nombre = ?, fecha_corte = DATE '2999-12-31'",
                "Simulacro: ataca el sistema");
        jdbc.execute("SET LOCAL search_path TO " + esquema + ", public");
        for (String tabla : VIGILADAS) {
            String donde = jdbc.queryForObject("""
                    SELECT n.nspname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                    WHERE c.oid = to_regclass(?)""", String.class, tabla);
            if (!esquema.equals(donde)) {
                throw new IllegalStateException("el simulacro no aisló la tabla " + tabla + "; no se corre el ataque");
            }
        }
        return esquema;
    }

    private static String citar(String nombre) {
        return '"' + nombre.replace("\"", "\"\"") + '"';
    }

    static byte[] bytes(int n) {
        byte[] b = new byte[n];
        AZAR.nextBytes(b);
        return b;
    }
}
