package com.hackcroma.beneficiarios.domain;

import com.hackcroma.shared.KAnonimato;

/**
 * Cuánta ayuda llegó a una zona frente a sus hogares afectados. `indice` = entregas / hogares:
 * 1 es una ayuda por hogar; por encima sobra en un lado, por debajo falta.
 *
 * @param atendidos   hogares distintos que recibieron algo (seudónimos distintos)
 * @param duplicados  hogares que recibieron la misma ayuda de dos o más actores dentro de la ventana
 * @param hogares     null si no hay dato de afectados para esa zona: el índice tampoco
 */
public record Cobertura(String divipola, String municipio, String zona, Double lat, Double lon, Integer hogares,
                        long entregas, long atendidos, long duplicados, Double indice, String estado, boolean sintetica) {

    /** Por debajo, falta ayuda. */
    public static final double DE_MENOS = 0.8;
    /** Por encima, sobra. Entre los dos, equilibrada. */
    public static final double DE_MAS = 1.2;

    /**
     * Lo que sale en GET /beneficiarios/cobertura: con k-anonimato ({@link KAnonimato}). Entregas, hogares atendidos
     * y duplicados de 1 a 4 salen como «<5»; con las entregas ocultas, el índice también (con los hogares se
     * despejaría). El estado se deja: es una categoría gruesa.
     */
    public record Publica(String divipola, String municipio, String zona, Double lat, Double lon, Integer hogares,
                          Object entregas, Object atendidos, Object duplicados, Double indice, String estado,
                          boolean sintetica, boolean protegida) {
    }

    public Publica publica() {
        boolean oculta = KAnonimato.oculta(entregas) || KAnonimato.oculta(atendidos) || KAnonimato.oculta(duplicados);
        return new Publica(divipola, municipio, zona, lat, lon, hogares, KAnonimato.celda(entregas),
                KAnonimato.celda(atendidos), KAnonimato.celda(duplicados), KAnonimato.oculta(entregas) ? null : indice,
                estado, sintetica, oculta);
    }

    public static Double indice(long entregas, Integer hogares) {
        return hogares == null || hogares == 0 ? null : Math.round(100.0 * entregas / hogares) / 100.0;
    }

    /** sin_ayuda, de_menos, equilibrada, de_mas o sin_dato (no se sabe cuántos hogares hay). */
    public static String clasificar(long entregas, Integer hogares) {
        if (hogares != null && hogares > 0 && entregas == 0) {
            return "sin_ayuda";
        }
        Double indice = indice(entregas, hogares);
        if (indice == null) {
            return "sin_dato";
        }
        return indice < DE_MENOS ? "de_menos" : indice > DE_MAS ? "de_mas" : "equilibrada";
    }
}
