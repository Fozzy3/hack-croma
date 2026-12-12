package com.hackcroma.asistente.domain;

/** Puerto de salida a la transcripción de voz. `tipo` es el media type ya validado (audio/webm, ...). */
public interface Transcriptor {

    String transcribir(byte[] audio, String tipo);
}
