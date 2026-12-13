package com.hackcroma.llamadas.domain;

import java.time.Instant;
import java.util.List;

/**
 * Un sorteo y su prueba. `semilla` y `seleccion` van vacías hasta revelar. `verificado` = la semilla
 * revelada da el hash comprometido, y el compromiso (con la huella de los pesos) quedó en la cadena antes
 * que la revelación. `entregas` trae el peso de riesgo de cada una, congelado al comprometer;
 * `huellaPesos` es null en los sorteos anteriores a los pesos (todas pesaban 1).
 */
public record Sorteo(long id, String semillaSha256, String semilla, String regla, long montoSiempre, int porcentaje,
                     int elegibles, String huellaEntregas, String huellaPesos, Instant creadoEn, Instant reveladoEn,
                     List<Muestreo.Entrega> entregas, List<Muestreo.Seleccion> seleccion, boolean verificado) {
}
