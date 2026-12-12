package com.hackcroma.cupo.domain;

import java.util.Optional;

/**
 * Precio de referencia para detectar sobreprecio. La implementa quien consulta
 * ClickHouse; mientras no exista, las asignaciones quedan "sin referencia".
 */
public interface PreciosReferencia {

    /** Mediana en pesos para el mismo ítem y unidad, o vacío si no hay datos. Lanza excepción si no pudo consultar. */
    Optional<Long> mediana(String item, String unidad);
}
