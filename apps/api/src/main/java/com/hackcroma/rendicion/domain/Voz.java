package com.hackcroma.rendicion.domain;

import java.util.Optional;

/** Puerto de salida a la síntesis de voz. Sin proveedor configurado, la web lee el texto con la voz del navegador. */
public interface Voz {

    boolean activa();

    /** MP3, o vacío si no está activa o el proveedor falló: la rendición sigue con el texto. */
    Optional<byte[]> sintetizar(String texto);
}
