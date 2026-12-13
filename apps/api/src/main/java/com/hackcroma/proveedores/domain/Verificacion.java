package com.hackcroma.proveedores.domain;

import java.time.LocalDate;

/**
 * Lo que dicen las fuentes, para compararlo con lo declarado. `matricula` y `corte` pueden faltar. `sanciones` son los
 * registros con antecedentes en la Procuraduría: nulo si no se consultó. `fuente` nombra las que respondieron
 * («SECOP, RUES y Procuraduría», «RUES», «simulado»…): contratos, multas y dirección solo valen si respondió SECOP.
 */
public record Verificacion(String fuente, int contratos, LocalDate matricula, int multas, int mismaDireccion, LocalDate corte,
                           Integer sanciones) {

    /** Sin Procuraduría. */
    public Verificacion(String fuente, int contratos, LocalDate matricula, int multas, int mismaDireccion, LocalDate corte) {
        this(fuente, contratos, matricula, multas, mismaDireccion, corte, null);
    }

    /** Si los contratos, multas y dirección vienen de SECOP (o del registro simulado de la demo). */
    public boolean conSecop() {
        return fuente.equals("simulado") || fuente.contains("SECOP");
    }
}
