package com.hackcroma.colusion.domain;

import java.util.Map;

/** `precios` va de ítem a precio unitario en pesos. `propuesta` es el texto que mandó el proveedor. */
public record Cotizacion(String nit, String razonSocial, String direccion, String propuesta, Map<String, Long> precios) {
}
