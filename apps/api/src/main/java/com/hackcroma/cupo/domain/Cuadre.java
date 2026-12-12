package com.hackcroma.cupo.domain;

import java.util.List;

/** El estado completo del cupo. `reservaPb` son los puntos sin repartir entre rubros. */
public record Cuadre(long total, int reservaPb, List<Rubro> rubros) {
}
