package com.hackcroma.llamadas.domain;

import java.time.Instant;
import java.util.List;

/**
 * Un sorteo y su prueba. `semilla` y `seleccion` van vacías hasta revelar. `verificado` = la semilla
 * revelada da el hash comprometido, y el compromiso quedó en la cadena antes que la revelación.
 */
public record Sorteo(long id, String semillaSha256, String semilla, String regla, long montoSiempre, int porcentaje,
                     int elegibles, String huellaEntregas, Instant creadoEn, Instant reveladoEn,
                     List<Muestreo.Seleccion> seleccion, boolean verificado) {
}
