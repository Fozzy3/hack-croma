package com.hackcroma.proveedores.domain;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

/**
 * Lo que una fuente sabe de una empresa para armar la red de proveedores. Cualquier campo puede faltar (null o vacío).
 *
 * <p>`representantes`, `socios` y `telefonos` son huellas SHA-256 ({@code shared.Huella}), nunca el documento ni el
 * número: no salen en la respuesta ni se guardan. `vende` son segmentos UNSPSC de dos dígitos de lo que la empresa ha
 * vendido (contratos en SECOP o el registro simulado). `ciiu` va en cuatro dígitos. `fuente` nombra de dónde salió.
 */
public record FichaRegistro(String nit, String razonSocial, LocalDate matricula, String ciiu, String direccion,
                            Set<String> representantes, Set<String> socios, Set<String> telefonos, Set<String> vende,
                            String fuente) {

    public FichaRegistro {
        representantes = representantes == null ? Set.of() : Set.copyOf(representantes);
        socios = socios == null ? Set.of() : Set.copyOf(socios);
        telefonos = telefonos == null ? Set.of() : Set.copyOf(telefonos);
        vende = vende == null ? Set.of() : Set.copyOf(vende);
    }

    /** Completa lo que falte en esta ficha con lo de `otra` (esta manda). Las huellas y lo vendido se suman. */
    public FichaRegistro completar(FichaRegistro otra) {
        if (otra == null) {
            return this;
        }
        return new FichaRegistro(nit, primero(razonSocial, otra.razonSocial), matricula != null ? matricula : otra.matricula,
                primero(ciiu, otra.ciiu), primero(direccion, otra.direccion), unir(representantes, otra.representantes),
                unir(socios, otra.socios), unir(telefonos, otra.telefonos), unir(vende, otra.vende),
                fuente.equals(otra.fuente) ? fuente : fuente + " · " + otra.fuente);
    }

    /** Que las huellas no terminen en un log. */
    @Override
    public String toString() {
        return "FichaRegistro[nit=%s, razonSocial=%s, fuente=%s]".formatted(nit, razonSocial, fuente);
    }

    private static String primero(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    private static Set<String> unir(Set<String> a, Set<String> b) {
        Set<String> todo = new HashSet<>(a);
        todo.addAll(b);
        return todo;
    }
}
