package com.hackcroma.alertas.domain;

import java.time.Instant;

/** Señala un riesgo, no un fraude. Es sobre un proveedor, una asignación o una factura. */
public record Alerta(long id, String tipo, Long proveedorId, Long asignacionId, Long facturaId, String sobre,
                     String evidencia, String estado, String justificacion, Instant creadaEn, Instant resueltaEn) {
}
