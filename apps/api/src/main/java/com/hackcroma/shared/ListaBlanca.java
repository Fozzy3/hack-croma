package com.hackcroma.shared;

import java.util.List;

/**
 * Los pocos nombres de tabla o de columna que se pegan a una sentencia SQL (un valor `?` no puede ser un nombre).
 * Hoy todos vienen de una lista cerrada del propio código; esta comprobación hace que, si mañana alguno llega de
 * un parámetro de la petición, falle aquí en vez de convertirse en inyección.
 */
public final class ListaBlanca {

    private ListaBlanca() {
    }

    /** Devuelve `valor` solo si es exactamente uno de `permitidos`; si no, lanza IllegalArgumentException. */
    public static String de(String valor, String... permitidos) {
        if (valor != null && List.of(permitidos).contains(valor)) {
            return valor;
        }
        throw new IllegalArgumentException("nombre no permitido en la consulta");
    }
}
