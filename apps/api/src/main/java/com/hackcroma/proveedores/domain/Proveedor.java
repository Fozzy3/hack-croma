package com.hackcroma.proveedores.domain;

import java.time.LocalDate;

/**
 * `estado` es aprobado, revision o rechazado; los motivos son sus alertas. `montoMaximo` null = sin límite propio.
 * `verificacion` null = ninguna fuente respondió al inscribirlo.
 */
public record Proveedor(long id, String nit, String razonSocial, LocalDate fechaCreacion, String ciiu, String direccion,
                        int contratosPrevios, boolean beneficiarios, boolean antecedentes, LocalDate inscritoEn,
                        Long montoMaximo, long asignado, String estado, Verificacion verificacion) {
}
