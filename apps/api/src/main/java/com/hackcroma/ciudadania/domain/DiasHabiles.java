package com.hackcroma.ciudadania.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.TemporalAdjusters;
import java.util.Set;

/** Días hábiles en Colombia: sin sábados, domingos ni festivos (Ley 51 de 1983). */
public final class DiasHabiles {

    private static final Set<MonthDay> FIJOS = Set.of(MonthDay.of(1, 1), MonthDay.of(5, 1), MonthDay.of(7, 20),
            MonthDay.of(8, 7), MonthDay.of(12, 8), MonthDay.of(12, 25));
    /** Se corren al lunes siguiente. */
    private static final Set<MonthDay> AL_LUNES = Set.of(MonthDay.of(1, 6), MonthDay.of(3, 19), MonthDay.of(6, 29),
            MonthDay.of(8, 15), MonthDay.of(10, 12), MonthDay.of(11, 1), MonthDay.of(11, 11));
    /** Días desde el domingo de Pascua: jueves y viernes santos, Ascensión, Corpus Christi y Sagrado Corazón, ya en lunes. */
    private static final Set<Integer> DESDE_PASCUA = Set.of(-3, -2, 43, 64, 71);

    private DiasHabiles() {
    }

    /** El plazo empieza a contar el día hábil siguiente. */
    public static LocalDate sumar(LocalDate desde, int dias) {
        LocalDate d = desde;
        for (int faltan = dias; faltan > 0; ) {
            d = d.plusDays(1);
            if (habil(d)) {
                faltan--;
            }
        }
        return d;
    }

    static boolean habil(LocalDate d) {
        return d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY && !festivo(d);
    }

    static boolean festivo(LocalDate d) {
        return FIJOS.contains(MonthDay.from(d))
                || AL_LUNES.stream().anyMatch(f -> f.atYear(d.getYear())
                        .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY)).equals(d))
                || DESDE_PASCUA.stream().anyMatch(n -> pascua(d.getYear()).plusDays(n).equals(d));
    }

    /** Algoritmo gregoriano anónimo. */
    static LocalDate pascua(int anio) {
        int a = anio % 19;
        int b = anio / 100;
        int c = anio % 100;
        int h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30;
        int l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int n = h + l - 7 * m + 114;
        return LocalDate.of(anio, n / 31, n % 31 + 1);
    }
}
