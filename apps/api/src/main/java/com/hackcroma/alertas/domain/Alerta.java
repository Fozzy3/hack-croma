package com.hackcroma.alertas.domain;

import java.time.Instant;

/**
 * Señala un riesgo, no un fraude. Es sobre un proveedor, una asignación o una factura. `motivo` es el de
 * {@link MotivoResolucion} cuando una persona la decidió; null si está abierta o se cerró en cascada.
 */
public record Alerta(long id, String tipo, Long proveedorId, Long asignacionId, Long facturaId, String sobre,
                     String evidencia, String estado, String justificacion, Instant creadaEn, Instant resueltaEn,
                     String motivo) {
}
