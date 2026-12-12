package com.hackcroma.analisis.infrastructure.persistence;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.cupo.domain.PreciosReferencia;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/** Mediana de la Tienda Virtual para el mismo ítem y la misma unidad. Sin warehouse configurado no hay referencia. */
@Component
@AnalisisModule
public class PreciosWarehouse implements PreciosReferencia {

    private final AnalisisDb db;

    public PreciosWarehouse(AnalisisDb db) {
        this.db = db;
    }

    @Override
    public Optional<Long> mediana(String item, String unidad) {
        if (!db.configurada()) {
            return Optional.empty();
        }
        return db.one("""
                SELECT mediana FROM mart.precios_referencia
                WHERE translate(lower(item), 'áéíóúü', 'aeiouu') = translate(lower(:item), 'áéíóúü', 'aeiouu') AND lower(unidad) = lower(:unidad) AND mediana > 0
                ORDER BY n DESC LIMIT 1""", Map.of("item", item, "unidad", unidad))
                .map(fila -> Math.round(((Number) fila.get("mediana")).doubleValue()));
    }
}
