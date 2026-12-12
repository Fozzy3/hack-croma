package com.hackcroma.proveedores.domain;

import java.time.LocalDate;

/** Lo que dice la fuente, para compararlo con lo declarado. `matricula` y `corte` pueden faltar. */
public record Verificacion(String fuente, int contratos, LocalDate matricula, int multas, int mismaDireccion, LocalDate corte) {
}
