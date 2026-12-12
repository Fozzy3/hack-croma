package com.hackcroma.proveedores.domain;

import java.time.LocalDate;

/**
 * `beneficiarios` dice si entregó la declaración de beneficiarios finales y
 * `antecedentes` si tiene sanciones. Los nombres de esas personas no se guardan.
 */
public record SolicitudProveedor(String nit, String razonSocial, LocalDate fechaCreacion, String ciiu, String direccion,
                                 int contratosPrevios, boolean beneficiarios, boolean antecedentes) {
}
