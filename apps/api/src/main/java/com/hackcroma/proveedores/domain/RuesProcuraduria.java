package com.hackcroma.proveedores.domain;

import java.time.LocalDate;
import java.util.Optional;

/** RUES y Procuraduría en vivo (Croma). Solo recibe NIT de empresa. Lanza excepción si la fuente no responde. */
public interface RuesProcuraduria {

    /** Fecha de matrícula en el RUES. Vacío si la empresa no aparece o no la trae. */
    Optional<LocalDate> matricula(String nit);

    /** Registros con antecedentes disciplinarios en la Procuraduría; 0 si no tiene. */
    int antecedentes(String nit);

    /**
     * La empresa en el RUES para la red de proveedores: representantes, socios y teléfonos solo como huellas. Usa la
     * misma consulta (y la misma caché) que la matrícula. Vacío si no aparece.
     */
    default Optional<FichaRegistro> ficha(String nit) {
        return Optional.empty();
    }
}
