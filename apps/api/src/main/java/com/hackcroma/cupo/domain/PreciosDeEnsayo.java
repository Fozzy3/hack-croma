package com.hackcroma.cupo.domain;

import java.util.Optional;
import java.util.function.Supplier;

/**
 * Precios de referencia fijos para el agente atacante (demo, red team), solo en el hilo que corre su simulacro.
 *
 * El agente necesita que la misma semilla dé siempre el mismo resultado, con o sin la bodega conectada: si el precio
 * viniera de la Tienda Virtual, una corrida sin bodega dejaría todo «sin referencia» y otra con bodega cambiaría según
 * los datos del día. Es como la DIAN simulada para los NIT 999: lo demás (banda, factor geográfico, reglas) es el de
 * siempre. Fuera del simulacro nunca está activo y {@link #o(Supplier)} devuelve la fuente real.
 */
public final class PreciosDeEnsayo {

    private static final ThreadLocal<PreciosReferencia> ACTIVOS = new ThreadLocal<>();

    private PreciosDeEnsayo() {
    }

    /** Los de ensayo si el hilo está en el simulacro del agente; si no, la fuente de siempre (puede ser null). */
    public static PreciosReferencia o(Supplier<PreciosReferencia> real) {
        return Optional.ofNullable(ACTIVOS.get()).orElseGet(real);
    }

    /** Corre `trabajo` con estos precios y los quita al terminar, pase lo que pase. */
    public static <T> T con(PreciosReferencia precios, Supplier<T> trabajo) {
        ACTIVOS.set(precios);
        try {
            return trabajo.get();
        } finally {
            ACTIVOS.remove();
        }
    }
}
