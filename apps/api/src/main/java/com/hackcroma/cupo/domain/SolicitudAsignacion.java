package com.hackcroma.cupo.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.hackcroma.colusion.domain.Cotizacion;
import java.util.List;

/**
 * `acto` es el acto administrativo que justifica el contrato (docs/legal.md, regla L2).
 *
 * `cotizaciones` es opcional: las ofertas que compitieron por este contrato. Si llegan, se comparan
 * (señales de colusión); en rojo el contrato queda en revisión hasta que lo decida el supervisor.
 *
 * `justificacion` es opcional en la fase 1 de la urgencia, obligatoria desde la fase 2 y reforzada en
 * la fase 3 (ver {@link Fase}): por qué este contrato no da espera a la modalidad ordinaria.
 */
public record SolicitudAsignacion(long actorId, long rubroId, long proveedorId, String municipio, String item,
                                  String unidad, long cantidad, long precioUnitario, String acto,
                                  List<Cotizacion> cotizaciones, String justificacion) {

    @JsonCreator
    public SolicitudAsignacion {
    }

    /** Sin justificación: como se pedía antes de las fases de la urgencia. */
    public SolicitudAsignacion(long actorId, long rubroId, long proveedorId, String municipio, String item,
                               String unidad, long cantidad, long precioUnitario, String acto,
                               List<Cotizacion> cotizaciones) {
        this(actorId, rubroId, proveedorId, municipio, item, unidad, cantidad, precioUnitario, acto, cotizaciones, null);
    }

    /** Sin cotizaciones: como se pedía antes. */
    public SolicitudAsignacion(long actorId, long rubroId, long proveedorId, String municipio, String item,
                               String unidad, long cantidad, long precioUnitario, String acto) {
        this(actorId, rubroId, proveedorId, municipio, item, unidad, cantidad, precioUnitario, acto, null, null);
    }

    /** La misma solicitud con otra justificación: el simulador compara la misma compra en otra fase. */
    public SolicitudAsignacion conJustificacion(String texto) {
        return new SolicitudAsignacion(actorId, rubroId, proveedorId, municipio, item, unidad, cantidad, precioUnitario,
                acto, cotizaciones, texto);
    }

    public boolean conCotizaciones() {
        return cotizaciones != null && !cotizaciones.isEmpty();
    }
}
