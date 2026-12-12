package com.hackcroma.proveedores.domain;

/** NIT de empresa: nueve dígitos que empiezan por 8 o 9. Así una cédula no entra por error. */
public final class Nit {

    private static final int[] PESOS = {41, 37, 29, 23, 19, 17, 13, 7, 3};

    private Nit() {
    }

    /** Acepta puntos y dígito de verificación (800.197.268-4) y devuelve los nueve dígitos. */
    public static String normalizar(String texto) {
        String limpio = texto == null ? "" : texto.replaceAll("[.\\s]", "");
        if (!limpio.matches("[89]\\d{8}(-?\\d)?")) {
            throw new IllegalArgumentException("el NIT debe ser de una empresa: nueve dígitos que empiezan por 8 o 9");
        }
        String nit = limpio.substring(0, 9);
        if (limpio.length() > 9 && limpio.charAt(limpio.length() - 1) - '0' != digito(nit)) {
            throw new IllegalArgumentException("el dígito de verificación del NIT no corresponde");
        }
        return nit;
    }

    private static int digito(String nit) {
        int suma = 0;
        for (int i = 0; i < PESOS.length; i++) {
            suma += (nit.charAt(i) - '0') * PESOS[i];
        }
        int resto = suma % 11;
        return resto > 1 ? 11 - resto : resto;
    }
}
