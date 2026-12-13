package com.hackcroma.colusion.domain;

import com.hackcroma.proveedores.domain.FichaRegistro;
import java.util.Optional;
import java.util.Set;

/**
 * Lo que el data warehouse (datos abiertos) sabe de una empresa para la red: razón social, matrícula, CIIU, dirección y
 * los segmentos UNSPSC de sus contratos. No tiene personas: ni representantes, ni socios, ni teléfonos (datos.md).
 * Vacío si no está configurado. Lanza excepción si existe pero no responde.
 */
public interface RegistroWarehouse {

    Optional<FichaRegistro> ficha(String nit);

    /** Otras empresas con la misma dirección (mart.v_direccion_repetida: más de 20 es un edificio de oficinas y no cuenta). */
    Set<String> mismaDireccion(String nit);
}
