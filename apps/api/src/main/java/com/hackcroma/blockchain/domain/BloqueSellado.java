package com.hackcroma.blockchain.domain;

/**
 * Un bloque recién agregado a la cadena. Se publica dentro de la transacción que lo selló; quien lo escuche después
 * del commit sabe que el cambio quedó de verdad (si la transacción se revierte, como en los simulacros, no llega).
 */
public record BloqueSellado(long bloque, String contenido) {
}
