package com.hackcroma.reputacion.domain;

/**
 * La reputación del proveedor según lo que dice la comunidad, y cuánto le deja contratar (docs/reputacion.md).
 *
 * <pre>
 *   empieza en 100
 *   llamada no_recibio          −15
 *   llamada entrega_incompleta  −5 a −15, según lo que faltó (la mitad: −10)
 *   llamada atributo_distinto   −8
 *   llamada confirmado          +1, sin pasar de 100
 *   reporte ciudadano           −2 (sin verificar: pesa poco)
 *
 *   factor del cupo:  80 a 100 → 100 %
 *                     50 a 79  → baja en línea de 98 % a 50 %
 *                     menos de 50 → 0 %: no contrata hasta que el supervisor lo rehabilite (vuelve a 50)
 * </pre>
 *
 * Umbrales propuestos para la demo; se calibran con datos de entregas reales.
 */
public final class Reputacion {

    public static final int INICIAL = 100;
    public static final int MAXIMO = 100;
    public static final int SIN_RECORTE = 80;
    public static final int CRITICA = 50;
    public static final int CIEN_POR_CIENTO = 10_000;

    static final int NO_RECIBIO = -15;
    static final int ATRIBUTO_DISTINTO = -8;
    static final int INCOMPLETA_MINIMO = -5;
    static final int INCOMPLETA_MAXIMO = -15;
    static final int CONFIRMADO = 1;
    static final int REPORTE_CIUDADANO = -2;

    private Reputacion() {
    }

    /**
     * Cuánto mueve una respuesta. `veredicto` es el del cotejo; si la llamada no trajo cantidad (botones de antes o
     * respuesta clara del agente), se deduce de la respuesta: no → no_recibio, incompleto → entrega_incompleta, si →
     * confirmado. Lo demás (no_sabe, no_contesta) no mueve nada.
     */
    public static int porLlamada(String veredicto, Long esperada, Long reportada) {
        return switch (veredicto == null ? "" : veredicto) {
            case "no_recibio" -> NO_RECIBIO;
            case "atributo_distinto" -> ATRIBUTO_DISTINTO;
            case "confirmado" -> CONFIRMADO;
            case "entrega_incompleta" -> {
                if (esperada == null || reportada == null || esperada <= 0) {
                    yield (INCOMPLETA_MINIMO + INCOMPLETA_MAXIMO) / 2;
                }
                long faltan = Math.clamp(esperada - reportada, 0, esperada);
                // Redondeo hacia la penalidad mayor: nunca premia por redondear.
                long extra = Math.ceilDiv(faltan * (INCOMPLETA_MINIMO - INCOMPLETA_MAXIMO), esperada);
                yield (int) (INCOMPLETA_MINIMO - extra);
            }
            default -> 0;
        };
    }

    /** El veredicto de una llamada sin cotejo, a partir de la respuesta. */
    public static String veredicto(String veredicto, String respuesta) {
        if (veredicto != null) {
            return veredicto;
        }
        return switch (respuesta == null ? "" : respuesta) {
            case "no" -> "no_recibio";
            case "incompleto" -> "entrega_incompleta";
            case "si" -> "confirmado";
            default -> null;
        };
    }

    /** Solo cuentan los reportes que dicen algo de la entrega; «otro» no mueve la reputación. */
    public static int porReporte(String tipo) {
        return switch (tipo == null ? "" : tipo) {
            case "no_llego", "incompleto", "mala_calidad", "cobro_indebido" -> REPORTE_CIUDADANO;
            default -> 0;
        };
    }

    public static int aplicar(int puntaje, int delta) {
        return Math.clamp((long) puntaje + delta, 0, MAXIMO);
    }

    /** En puntos básicos: 10.000 es el 100 %. */
    public static int factorPb(int puntaje) {
        if (puntaje >= SIN_RECORTE) {
            return CIEN_POR_CIENTO;
        }
        if (puntaje < CRITICA) {
            return 0;
        }
        return CIEN_POR_CIENTO / 2 + (puntaje - CRITICA) * (CIEN_POR_CIENTO / 2) / (SIN_RECORTE - CRITICA);
    }

    /** Redondea hacia abajo, como los topes: nunca autoriza un peso de más. */
    public static long maximo(long base, int puntaje) {
        return Math.multiplyExact(base, factorPb(puntaje)) / CIEN_POR_CIENTO;
    }

    public static boolean critica(int puntaje) {
        return puntaje < CRITICA;
    }
}
