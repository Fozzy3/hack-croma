package com.hackcroma.blockchain.domain;

/**
 * `brokenAt` es el id del PRIMER bloque que no cuadra, no de todos: como el daño
 * se propaga hacia adelante, ese es el punto donde alguien metió mano. Si la cadena
 * está bien pero los datos ya no son los que selló, es el último bloque.
 */
public record Verification(boolean valid, int blocks, Long brokenAt) {
}
