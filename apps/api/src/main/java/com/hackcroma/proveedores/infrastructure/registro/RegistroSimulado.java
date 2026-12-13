package com.hackcroma.proveedores.infrastructure.registro;

import com.hackcroma.proveedores.domain.Verificacion;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

/**
 * Solo para la demo: las empresas ficticias (NIT 999…) no están en ninguna fuente real, así que responden desde esta
 * lista y la pantalla dice «Registro simulado». Nunca se usa con un NIT real.
 */
public final class RegistroSimulado {

    private static final Map<String, Verificacion> FICTICIAS = Map.of(
            "999000001", simulada(14, "2012-03-01"),
            "999000002", simulada(5, "2017-06-15"),
            "999000003", simulada(21, "2009-09-09"),
            "999000004", simulada(9, "2015-01-20"),
            "999000005", simulada(0, "2026-09-20"),
            "999000006", simulada(0, "2026-10-05"));

    private RegistroSimulado() {
    }

    public static boolean ficticia(String nit) {
        return nit.startsWith("999");
    }

    /** Vacío si es ficticia pero no está en la lista: como si ninguna fuente respondiera. */
    public static Optional<Verificacion> consultar(String nit) {
        return Optional.ofNullable(FICTICIAS.get(nit));
    }

    private static Verificacion simulada(int contratos, String matricula) {
        return new Verificacion("simulado", contratos, LocalDate.parse(matricula), 0, 0, null, 0);
    }
}
