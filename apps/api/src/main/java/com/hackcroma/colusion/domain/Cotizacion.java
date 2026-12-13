package com.hackcroma.colusion.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.hackcroma.shared.Huella;
import java.util.Map;

/**
 * `precios` va de ítem a precio unitario en pesos. `propuesta` es el texto que mandó el proveedor.
 *
 * `representante` es opcional: el documento del representante legal o su SHA-256 (64 hex). Solo se
 * compara su huella; el documento no se guarda ni se muestra (docs/legal.md: sin cédulas).
 */
public record Cotizacion(String nit, String razonSocial, String direccion, String propuesta, Map<String, Long> precios,
                         String representante) {

    @JsonCreator
    public Cotizacion {
    }

    /** Sin representante: lo que mandaban los clientes antes de la cuarta señal. */
    public Cotizacion(String nit, String razonSocial, String direccion, String propuesta, Map<String, Long> precios) {
        this(nit, razonSocial, direccion, propuesta, precios, null);
    }

    /** Que el documento no termine en un log por accidente. */
    @Override
    public String toString() {
        return "Cotizacion[nit=%s, razonSocial=%s]".formatted(nit, razonSocial);
    }

    /**
     * SHA-256 del documento normalizado: sin puntos, guiones ni espacios, en mayúsculas. Si ya llega una
     * huella de 64 caracteres hexadecimales (así puede mandarla el RUES por Croma) se usa tal cual. Null si no hay.
     */
    public static String huellaRepresentante(String documento) {
        return Huella.documento(documento);
    }
}
