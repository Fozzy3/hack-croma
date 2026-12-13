package com.hackcroma.cupo.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.hackcroma.colusion.domain.Cotizacion;
import java.util.List;

/**
 * `acto` es el acto administrativo que justifica el contrato (docs/legal.md, regla L2).
 *
 * `cotizaciones` es opcional: las ofertas que compitieron por este contrato. Si llegan, se comparan
 * (señales de colusión); en rojo el contrato queda en revisión hasta que lo decida el revisor.
 */
public record SolicitudAsignacion(long actorId, long rubroId, long proveedorId, String municipio, String item,
                                  String unidad, long cantidad, long precioUnitario, String acto,
                                  List<Cotizacion> cotizaciones) {

    @JsonCreator
    public SolicitudAsignacion {
    }

    /** Sin cotizaciones: como se pedía antes. */
    public SolicitudAsignacion(long actorId, long rubroId, long proveedorId, String municipio, String item,
                               String unidad, long cantidad, long precioUnitario, String acto) {
        this(actorId, rubroId, proveedorId, municipio, item, unidad, cantidad, precioUnitario, acto, null);
    }

    public boolean conCotizaciones() {
        return cotizaciones != null && !cotizaciones.isEmpty();
    }
}
