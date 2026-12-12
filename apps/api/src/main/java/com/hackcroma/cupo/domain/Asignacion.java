package com.hackcroma.cupo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * `estado` es aceptada, bloqueada, revision, rechazada o anulada. Solo la aceptada descuenta
 * cupo; si se bloqueó, `regla` dice cuál falló. `precioReferencia` es null sin datos.
 */
public record Asignacion(long id, long actorId, long rubroId, Long proveedorId, String proveedor, String municipio,
                         String item, String unidad, long cantidad, long precioUnitario, long valor, String acto,
                         Long precioReferencia, String rol, String estado, String regla, long faltante) {

    @JsonProperty
    public boolean activa() {
        return "aceptada".equals(estado);
    }
}
