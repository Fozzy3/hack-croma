package com.hackcroma.llamadas.domain;

import java.time.Instant;

/** Una llamada telefónica real. Del número solo quedan los dos últimos dígitos (y, en la ronda, su HMAC). */
public record LlamadaReal(long id, Long llamadaId, String conversacion, String telefonoFinal, String estado,
                          String respuesta, String origen, String transcripcion, String transcripcionSha256,
                          Instant inicio, Integer duracionSeg, Instant creadaEn, Instant terminadaEn,
                          Long cantidadReportada, String atributoReportado) {
}
