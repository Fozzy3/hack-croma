package com.hackcroma.cupo.domain;

/** `acto` es el acto administrativo que justifica el contrato (docs/legal.md, regla L2). */
public record SolicitudAsignacion(long actorId, long rubroId, String proveedor, String municipio, String item,
                                  long cantidad, long precioUnitario, String acto) {
}
