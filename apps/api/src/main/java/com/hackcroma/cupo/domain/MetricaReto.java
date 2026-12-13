package com.hackcroma.cupo.domain;

import java.time.Instant;

/**
 * La métrica de éxito que propone el reto: qué parte del gasto ya tiene los cuatro soportes (proveedor validado,
 * rubro aprobado, factura y recibido completo). El gasto es lo facturado en contratos aceptados; `porcentaje` va de 0
 * a 100 y es null si todavía no hay nada facturado. Lo pagado siempre los tiene: sin ellos la API no deja pagar.
 */
public record MetricaReto(Double porcentaje, long conSoportes, long facturado, long pagado, long pagadoConSoportes,
                          Instant calculadoEn) {
}
