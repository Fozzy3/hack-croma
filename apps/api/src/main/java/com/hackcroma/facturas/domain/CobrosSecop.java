package com.hackcroma.facturas.domain;

import java.util.Optional;

/** Facturas que ya se cobraron en contratos de SECOP II. */
public interface CobrosSecop {

    /** Falso si no hay dónde consultar: entonces la pantalla dice «sin consultar». */
    boolean disponible(String cufe);

    /** Dónde se cobró ese CUFE, o vacío. Lanza excepción si no pudo consultar. */
    Optional<String> buscar(String cufe);
}
