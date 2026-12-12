package com.hackcroma.asistente.domain;

/** Puerto de salida al estado de la emergencia, ya resumido en texto para el prompt. */
public interface Contexto {

    String resumen();
}
