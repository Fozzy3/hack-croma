package com.hackcroma.shared;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * k-anonimato en lo que se publica: un conteo de 1 a {@link #K}-1 sobre personas naturales (reportes de vecinos,
 * entregas a hogares, hogares atendidos) puede señalar a alguien en una vereda pequeña. Esas celdas salen como
 * {@code "<5"}. El 0 sí se muestra: no señala a nadie.
 *
 * <p>Supresión secundaria: si un grupo publica su total y solo una de sus celdas queda oculta, se despeja restando.
 * Por eso {@link #grupo} oculta también la celda visible más pequeña del grupo.
 *
 * <p>Se aplica en los controladores de lo público; los servicios siguen devolviendo el número real para las reglas
 * internas (alertas, umbrales). Ley 1581 de 2012 y docs/legal.md.
 */
public final class KAnonimato {

    public static final int K = 5;
    public static final String MENOS = "<" + K;

    private KAnonimato() {
    }

    public static boolean oculta(long n) {
        return n > 0 && n < K;
    }

    /** El número tal cual, o {@code "<5"}. */
    public static Object celda(long n) {
        return oculta(n) ? MENOS : n;
    }

    /** null y lo que no es número quedan igual. */
    public static Object celda(Object valor) {
        return valor instanceof Number n ? celda(n.longValue()) : valor;
    }

    /**
     * Celdas de un grupo cuyo total también se publica. Si queda exactamente una celda oculta, se oculta además la
     * menor visible distinta de cero: así ninguna se despeja restando del total.
     */
    public static List<Object> grupo(List<Long> celdas) {
        boolean[] ocultas = new boolean[celdas.size()];
        int cuantas = 0;
        for (int i = 0; i < celdas.size(); i++) {
            ocultas[i] = oculta(celdas.get(i));
            cuantas += ocultas[i] ? 1 : 0;
        }
        if (cuantas == 1) {
            IntStream.range(0, celdas.size()).filter(i -> !ocultas[i] && celdas.get(i) > 0)
                    .boxed().min(Comparator.comparingLong(celdas::get))
                    .ifPresent(i -> ocultas[i] = true);
        }
        List<Object> salida = new ArrayList<>(celdas.size());
        for (int i = 0; i < celdas.size(); i++) {
            long n = celdas.get(i);
            salida.add(ocultas[i] ? (oculta(n) ? MENOS : "≥" + K) : n);
        }
        return salida;
    }

    /** Cambia en la fila, si están, los campos dados por su celda. */
    public static Map<String, Object> suprimir(Map<String, Object> fila, String... campos) {
        for (String c : campos) {
            if (fila.containsKey(c)) {
                fila.put(c, celda(fila.get(c)));
            }
        }
        return fila;
    }
}
