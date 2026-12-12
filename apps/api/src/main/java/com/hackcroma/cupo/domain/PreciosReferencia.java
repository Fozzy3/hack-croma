package com.hackcroma.cupo.domain;

import java.util.Optional;

/**
 * Precio de referencia para detectar sobreprecio. Sin quien la implemente,
 * las asignaciones quedan "sin referencia".
 */
public interface PreciosReferencia {

    /** Para el mismo ítem, o el más parecido, y la misma unidad. Vacío si no hay datos. Lanza excepción si no pudo consultar. */
    Optional<Referencia> mediana(String item, String unidad);

    /** `item` es con el que se comparó, que puede no ser el que se escribió. */
    record Referencia(String item, long mediana) {
    }
}
