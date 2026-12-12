package com.hackcroma.asistente.domain;

/**
 * Lo que dice un eslabón del guardrail. Bloqueado lleva `motivo`: fuera_de_alcance, datos_sensibles,
 * instrucciones, vacio o demasiado_largo.
 */
public record Veredicto(boolean bloqueado, String motivo) {

    public static final Veredicto PASA = new Veredicto(false, null);

    public static Veredicto bloquear(String motivo) {
        return new Veredicto(true, motivo);
    }
}
