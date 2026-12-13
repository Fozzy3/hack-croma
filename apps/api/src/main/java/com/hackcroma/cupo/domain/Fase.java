package com.hackcroma.cupo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import static com.hackcroma.shared.Movimientos.pesos;

/**
 * En qué momento de la urgencia está una fecha. La contratación directa por calamidad o desastre
 * (Ley 1523 de 2012, art. 66, y Decreto 1420 de 2026 según la C-394) vale hasta 12 meses después de
 * la declaratoria, pero el día 3 no es el mes 8: cuanto más lejos del desastre, más se exige.
 *
 * Las fases y sus umbrales son una política propuesta, no están en la ley **(lectura nuestra)**:
 * <ul>
 *   <li>Fase 1, días 1 a 15: tope completo para una sola asignación directa.</li>
 *   <li>Fase 2, días 16 a 90: la mitad del tope y justificación obligatoria (U3).</li>
 *   <li>Fase 3, días 91 a 365: la quinta parte; sin justificación reforzada, a revisión (U4).</li>
 *   <li>Después del día 365, o antes de la declaratoria: no hay contratación directa (U1).</li>
 * </ul>
 *
 * `numero` es 1, 2 o 3; 0 fuera de la vigencia. `dia` cuenta desde 1 el día de la declaratoria.
 * `topeDirecto` es el máximo de una sola asignación directa, 0 fuera de la vigencia.
 * `reforzadaMinimo` son los caracteres que pide la justificación reforzada; 0 si la fase no la pide.
 */
public record Fase(int numero, String nombre, long dia, LocalDate declaratoria, LocalDate fecha, LocalDate hasta,
                   long topeDirecto, int porcentajeTope, boolean exigeJustificacion, int reforzadaMinimo,
                   List<String> requisitos) {

    public static final String NORMA = "Ley 1523 de 2012, art. 66";

    /** Umbrales configurables: último día de cada fase, porcentaje del tope en cada una y la base en pesos. */
    public record Umbrales(int finFase1, int finFase2, int vigencia, int pctFase1, int pctFase2, int pctFase3,
                           long base, int reforzada) {

        public Umbrales {
            if (finFase1 < 1 || finFase2 <= finFase1 || vigencia <= finFase2) {
                throw new IllegalArgumentException("las fases deben ir en orden: 1 <= fase 1 < fase 2 < vigencia");
            }
            if (base <= 0 || reforzada < 1 || pctFase1 < 0 || pctFase2 < 0 || pctFase3 < 0) {
                throw new IllegalArgumentException("los umbrales de las fases deben ser positivos");
            }
        }

        public static Umbrales porDefecto() {
            return new Umbrales(15, 90, 365, 100, 50, 20, 1_500_000_000L, 150);
        }
    }

    public static Fase de(LocalDate declaratoria, LocalDate fecha, Umbrales u) {
        long dia = ChronoUnit.DAYS.between(declaratoria, fecha) + 1;
        if (dia < 1 || dia > u.vigencia()) {
            String por = dia < 1 ? "todavía no hay declaratoria de desastre" : "pasaron los %d días de la declaratoria".formatted(u.vigencia());
            return new Fase(0, dia < 1 ? "Antes de la declaratoria" : "Contratación directa vencida", dia, declaratoria, fecha,
                    null, 0, 0, true, 0, List.of("No se asigna por contratación directa: " + por
                            + ". Hay que ir por la modalidad ordinaria (" + NORMA + ")."));
        }
        int numero = dia <= u.finFase1() ? 1 : dia <= u.finFase2() ? 2 : 3;
        int pct = switch (numero) {
            case 1 -> u.pctFase1();
            case 2 -> u.pctFase2();
            default -> u.pctFase3();
        };
        long hastaDia = switch (numero) {
            case 1 -> u.finFase1();
            case 2 -> u.finFase2();
            default -> u.vigencia();
        };
        long tope = Math.multiplyExact(u.base(), pct) / 100;
        boolean justificacion = numero >= 2;
        int reforzada = numero == 3 ? u.reforzada() : 0;
        List<String> requisitos = new ArrayList<>();
        requisitos.add("Una sola asignación directa hasta " + pesos(tope) + " (" + pct + " % de la base).");
        if (justificacion) {
            requisitos.add("Justificación obligatoria: por qué no da espera a la modalidad ordinaria.");
        }
        if (reforzada > 0) {
            requisitos.add("Justificación reforzada de " + reforzada + " caracteres o más; si no, la asignación pasa por el supervisor.");
        }
        String nombre = switch (numero) {
            case 1 -> "Fase 1: respuesta inmediata";
            case 2 -> "Fase 2: estabilización";
            default -> "Fase 3: recuperación";
        };
        return new Fase(numero, nombre, dia, declaratoria, fecha, declaratoria.plusDays(hastaDia - 1), tope, pct,
                justificacion, reforzada, List.copyOf(requisitos));
    }

    @JsonProperty
    public boolean vigente() {
        return numero > 0;
    }

    /** Lo que la fase le exige a una asignación de `valor` con esta `justificacion`. */
    public Evaluacion evaluar(long valor, String justificacion) {
        String texto = justificacion == null ? "" : justificacion.strip();
        if (!vigente()) {
            return new Evaluacion("U1", 0, null);
        }
        if (valor > topeDirecto) {
            return new Evaluacion("U2", valor - topeDirecto, null);
        }
        if (exigeJustificacion && texto.isEmpty()) {
            return new Evaluacion("U3", 0, null);
        }
        if (reforzadaMinimo > 0 && texto.length() < reforzadaMinimo) {
            return new Evaluacion(null, 0, "U4: día %d de la emergencia (%s). La justificación tiene %d caracteres y la fase pide %d o más; "
                    .formatted(dia, nombre, texto.length(), reforzadaMinimo)
                    + "pasa por el supervisor antes de usar cupo (" + NORMA + ").");
        }
        return new Evaluacion(null, 0, null);
    }

    /** `regla` bloquea; `revision` (sin regla) manda la asignación al supervisor con esa evidencia. */
    public record Evaluacion(String regla, long faltante, String revision) {
    }

    public static String mensaje(String regla) {
        return switch (regla) {
            case "U1" -> "La contratación directa no está cubierta por la declaratoria en esa fecha (" + NORMA + ")";
            case "U2" -> "Supera el tope de una asignación directa en esta fase de la urgencia (" + NORMA + ")";
            case "U3" -> "Desde la fase 2 de la urgencia la asignación directa necesita justificación (" + NORMA + ")";
            default -> null;
        };
    }
}
