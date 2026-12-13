package com.hackcroma.cupo.domain;

import com.hackcroma.shared.Movimientos;

/**
 * Banda de precio ajustada por geografía: ajustada = base × factor; hay sobreprecio por encima de ajustada × 1,3.
 * `factor` es null si no se ubicó el municipio: entonces la banda es la plana de siempre.
 */
public record BandaPrecio(long base, String fuente, Geografia.Factor factor, long ajustada, long umbral) {

    /** Fuente por defecto: la mediana de la Tienda Virtual (mart.precios_referencia). */
    public static final String TVEC = "mediana de la Tienda Virtual (TVEC)";

    public static BandaPrecio de(long base, String fuente, Geografia.Factor factor) {
        long ajustada = factor == null ? base : Math.round(base * factor.factor());
        return new BandaPrecio(base, fuente, factor, ajustada, Math.round(ajustada * 1.3));
    }

    public static BandaPrecio de(long base, String municipio) {
        return de(base, TVEC, Geografia.factor(municipio).orElse(null));
    }

    /** Misma regla de siempre (más de 30 % por encima), pero contra la banda ajustada. */
    public boolean excede(long precio) {
        return precio * 10 > ajustada * 13;
    }

    /** Porcentaje sobre la banda ajustada; negativo si cobra menos. */
    public long desviacionPct(long precio) {
        return ajustada == 0 ? 0 : Math.round((precio - ajustada) * 100.0 / ajustada);
    }

    /** El desglose que lee quien revisa la alerta. */
    public String explicar(long precio, String item) {
        String desviacion = "Precio unitario de %s: %+d %% sobre la banda ajustada (umbral %s, +30 %%)."
                .formatted(Movimientos.pesos(precio), desviacionPct(precio), Movimientos.pesos(umbral));
        String origen = "Precio base %s, %s para «%s».".formatted(Movimientos.pesos(base), fuente, item);
        if (factor == null) {
            return origen + " Sin factor geográfico: no se ubicó el municipio en DIVIPOLA. " + desviacion;
        }
        return "%s Factor geográfico ×%s para %s (%s): %s. Banda ajustada %s. %s".formatted(origen,
                Geografia.decimal(factor.factor()), factor.municipio(), factor.departamento(), factor.razon(),
                Movimientos.pesos(ajustada), desviacion);
    }
}
