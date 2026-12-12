package com.hackcroma.llamadas.domain;

/** `respuesta` es si, no, incompleto, no_sabe o no_contesta; null mientras no contesten. */
public record Llamada(long id, long facturaId, boolean simulada, String respuesta) {

    /** Lo que necesita el celular para sonar. `agente` es el de ElevenLabs; vacío = habla el propio celular. */
    public record Entrante(long id, String item, String municipio, String agente) {
    }
}
