package com.hackcroma.asistente.domain;

import java.time.Duration;

/**
 * Un control del guardrail. La cadena los corre del más barato al más caro y el primero que bloquea,
 * decide. Si uno falla o se pasa de su presupuesto, se salta: el prompt acotado sigue protegiendo.
 */
public interface Eslabon {

    /** Lo que se devuelve en `guardia.fuente`: reglas, laya o deepinfra. */
    String fuente();

    /** Cero = corre en el mismo hilo y sin límite, para lo que tarda microsegundos. */
    Duration presupuesto();

    /** Apagado = no configurado (sin URL o sin key): se salta sin intentarlo. */
    default boolean activo() {
        return true;
    }

    Veredicto evaluar(String texto);
}
