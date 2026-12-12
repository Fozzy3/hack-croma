package com.hackcroma.cupo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Un rubro con su tope ya calculado sobre el total comprometido. */
public record Rubro(long id, String nombre, int porcentajePb, String ciiu, long tope, long asignado, long facturado,
                    long pagado) {

    public static final int CIEN_POR_CIENTO = 10_000;

    /** Redondea hacia abajo: nunca autoriza un peso de más. */
    public static long tope(long total, int porcentajePb) {
        return Math.multiplyExact(total, porcentajePb) / CIEN_POR_CIENTO;
    }

    @JsonProperty
    public long disponible() {
        return Math.max(0, tope - asignado);
    }

    /** Lo asignado por encima del tope, cuando el total baja después de asignar. */
    @JsonProperty
    public long excedente() {
        return Math.max(0, asignado - tope);
    }
}
