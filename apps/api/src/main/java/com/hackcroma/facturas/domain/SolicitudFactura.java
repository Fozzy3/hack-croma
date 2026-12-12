package com.hackcroma.facturas.domain;

import java.time.LocalDate;

/** `maquinas` y `dias` solo van cuando se cobran horas de maquinaria: la cantidad son las horas. */
public record SolicitudFactura(long asignacionId, String nit, String numero, String cufe, LocalDate fecha, long cantidad,
                               long precioUnitario, Integer maquinas, Integer dias) {
}
