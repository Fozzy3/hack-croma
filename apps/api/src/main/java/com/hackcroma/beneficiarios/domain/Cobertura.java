package com.hackcroma.beneficiarios.domain;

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
