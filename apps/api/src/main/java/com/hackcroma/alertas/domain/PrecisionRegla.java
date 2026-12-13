package com.hackcroma.alertas.domain;

import java.util.Map;

/**
 * Cómo le va a una regla (un tipo de alerta) frente al criterio humano. `precision` es confirmadas / (confirmadas +
 * descartadas), null mientras nadie haya decidido una. Solo cuentan las decididas por una persona (con motivo).
 * `motivos` cuenta cada motivo registrado.
 */
public record PrecisionRegla(String tipo, long confirmadas, long descartadas, long abiertas, Double precision,
                             Map<String, Long> motivos) {
}
