package com.hackcroma.asistente.domain;

import java.util.Locale;

/** Por dónde llega la pregunta. Solo cambia la forma de la respuesta, no los datos ni las reglas. */
public enum Canal {

    WEB("Responde con Markdown simple: negritas y listas cortas, sin tablas ni encabezados."),
    VOZ("La respuesta se va a leer en voz alta: máximo tres frases, texto corrido, sin listas, sin Markdown "
            + "y sin símbolos. Escribe las cifras como número seguido de la palabra pesos."),
    TELEGRAM("Responde en texto plano, sin Markdown. Si hace falta una lista, que sea corta y con guiones.");

    public final String instruccion;

    Canal(String instruccion) {
        this.instruccion = instruccion;
    }

    /** Null es la web, que es el canal por defecto. */
    public static Canal de(String valor) {
        if (valor == null || valor.isBlank()) {
            return WEB;
        }
        try {
            return valueOf(valor.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("el canal debe ser web, voz o telegram");
        }
    }
}
