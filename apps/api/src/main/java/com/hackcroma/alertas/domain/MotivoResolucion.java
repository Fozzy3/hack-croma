package com.hackcroma.alertas.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Por qué el supervisor decidió una alerta. Junto con la justificación (texto libre) es la calibración humana:
 * de aquí sale la precisión de cada regla. Cada motivo vale al confirmar, al descartar o en los dos.
 */
public enum MotivoResolucion {
    RIESGO_CONFIRMADO(true, false),
    SIN_SOPORTE(true, false),
    FALSO_POSITIVO(false, true),
    JUSTIFICADO(false, true),
    DATO_ERRONEO(false, true),
    OTRO(true, true);

    private final boolean alConfirmar;
    private final boolean alDescartar;

    MotivoResolucion(boolean alConfirmar, boolean alDescartar) {
        this.alConfirmar = alConfirmar;
        this.alDescartar = alDescartar;
    }

    public String codigo() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** `liberar` es descartar la alerta; si no, se confirma. */
    public static MotivoResolucion leer(String codigo, boolean liberar) {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("falta el motivo: " + validos(liberar));
        }
        String limpio = codigo.strip().toLowerCase(Locale.ROOT);
        MotivoResolucion motivo = Arrays.stream(values()).filter(m -> m.codigo().equals(limpio)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("el motivo debe ser " + validos(liberar)));
        if (liberar ? !motivo.alDescartar : !motivo.alConfirmar) {
            throw new IllegalArgumentException("al %s el motivo debe ser %s".formatted(liberar ? "liberar" : "confirmar", validos(liberar)));
        }
        return motivo;
    }

    private static String validos(boolean liberar) {
        return Arrays.stream(values()).filter(m -> liberar ? m.alDescartar : m.alConfirmar).map(MotivoResolucion::codigo)
                .collect(Collectors.joining(", "));
    }
}
