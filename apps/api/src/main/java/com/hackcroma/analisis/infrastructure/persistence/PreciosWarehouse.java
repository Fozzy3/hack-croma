package com.hackcroma.analisis.infrastructure.persistence;

import com.hackcroma.analisis.AnalisisModule;
import com.hackcroma.cupo.domain.PreciosReferencia;
import com.hackcroma.shared.Parecido;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Mediana de la Tienda Virtual para el ítem más parecido, con la misma unidad. Sin warehouse configurado no hay referencia. */
@Component
@AnalisisModule
public class PreciosWarehouse implements PreciosReferencia {

    /** Umbral propuesto: comparten la mitad de las palabras. */
    private static final double PARECIDO_MINIMO = 0.5;

    private final AnalisisDb db;

    public PreciosWarehouse(AnalisisDb db) {
        this.db = db;
    }

    @Override
    public Optional<Referencia> mediana(String item, String unidad) {
        if (!db.configurada()) {
            return Optional.empty();
        }
        // La palabra más larga acota la búsqueda; la comparación completa se hace aquí.
        String clave = Pattern.compile(" ").splitAsStream(Parecido.limpiar(item)).max(Comparator.comparingInt(String::length)).orElse("");
        String raiz = clave.length() > 4 ? clave.replaceFirst("e?s$", "") : clave;
        return db.list("""
                SELECT item, n, mediana FROM mart.precios_referencia
                WHERE translate(lower(item), 'áéíóúüñ', 'aeiouun') LIKE :raiz AND lower(unidad) = lower(:unidad) AND mediana > 0
                ORDER BY n DESC LIMIT 500""", Map.of("raiz", "%" + raiz + "%", "unidad", unidad)).stream()
                .filter(f -> parecido(item, f) >= PARECIDO_MINIMO)
                .max(Comparator.comparingDouble((Map<String, Object> f) -> parecido(item, f))
                        .thenComparing(f -> ((Number) f.get("n")).longValue()))
                .map(f -> new Referencia((String) f.get("item"), Math.round(((Number) f.get("mediana")).doubleValue())));
    }

    private static double parecido(String item, Map<String, Object> fila) {
        return Parecido.items(item, (String) fila.get("item"));
    }
}
