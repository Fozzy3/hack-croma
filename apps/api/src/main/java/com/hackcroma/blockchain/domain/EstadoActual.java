package com.hackcroma.blockchain.domain;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resume los datos que la cadena protege. Cada bloque guarda la huella del momento, y
 * verificar compara la última con la actual: así también se nota un cambio hecho
 * directo en la base o el borrado de los últimos bloques, que la cadena sola no ve.
 */
public interface EstadoActual {

    String VACIO = "vacío";

    Pattern MARCA = Pattern.compile(" \\| estado ([0-9a-f]{32})$");

    /** {@link #VACIO} si todavía no hay datos. */
    String huella();

    /** La huella que guardó un bloque, o null si es de antes de que existieran. */
    static String de(Block bloque) {
        Matcher m = MARCA.matcher(bloque.content());
        return m.find() ? m.group(1) : null;
    }
}
