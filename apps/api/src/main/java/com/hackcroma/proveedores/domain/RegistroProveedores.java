package com.hackcroma.proveedores.domain;

import java.util.Optional;

/** Historial de una empresa en fuentes oficiales. Vacío = nadie respondió; nunca significa que esté en regla. */
public interface RegistroProveedores {

    /** Lanza excepción si la fuente existe pero no se pudo consultar. */
    Optional<Verificacion> consultar(String nit);
}
