package com.hackcroma.proveedores.domain;

import java.util.Optional;

/**
 * Contratos, multas, dirección y, si la tiene, la matrícula de una empresa, desde el data warehouse (SECOP y RUES).
 * Vacío = no está configurado. Lanza excepción si existe pero no se pudo consultar.
 */
public interface HistorialSecop {

    Optional<Verificacion> consultar(String nit);
}
