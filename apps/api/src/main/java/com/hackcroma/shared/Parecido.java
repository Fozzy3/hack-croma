package com.hackcroma.shared;

import java.text.Normalizer;
import java.util.Locale;

/** Deja igual lo que una persona escribe de maneras distintas. Sirve para comparar, no para mostrar. */
public final class Parecido {

    private Parecido() {
    }

    /** Minúsculas, sin tildes ni signos, con un solo espacio. */
    public static String limpiar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").strip();
    }

    // ponytail: solo abreviaturas comunes; un geocodificador si las direcciones reales vienen más sucias.
    public static String direccion(String texto) {
        return limpiar(texto).replaceAll("\\b(calle|cll|cl)\\b", "cl").replaceAll("\\b(carrera|cra|kra|kr|cr)\\b", "cr")
                .replaceAll("\\b(avenida|av)\\b", "av").replaceAll("\\b(numero|nro|no)\\b", "").replaceAll(" +", " ").strip();
    }
}
