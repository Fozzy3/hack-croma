package com.hackcroma.facturas.domain;

import java.time.LocalDate;

/** `recibe` es la dependencia o entidad que recibe, no el nombre de una persona. */
public record SolicitudRecibido(String recibe, LocalDate fecha, long cantidad, String soporte) {
}
