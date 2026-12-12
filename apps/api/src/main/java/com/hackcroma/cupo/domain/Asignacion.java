package com.hackcroma.cupo.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Una asignación aceptada o un intento bloqueado; en ese caso `regla` dice cuál falló. */
public record Asignacion(long id, long actorId, long rubroId, String proveedor, String municipio, String item,
                         long cantidad, long precioUnitario, long valor, String acto, String regla, long faltante) {

    @JsonProperty
    public boolean activa() {
        return regla == null;
    }
}
