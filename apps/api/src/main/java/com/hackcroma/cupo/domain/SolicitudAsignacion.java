package com.hackcroma.cupo.domain;

/** `acto` es el acto administrativo que justifica el contrato (docs/legal.md, regla L2). */
public record SolicitudAsignacion(long actorId, long rubroId, long proveedorId, String municipio, String item,
                                  String unidad, long cantidad, long precioUnitario, String acto) {
}
