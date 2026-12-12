package com.hackcroma.shared;

import java.text.Normalizer;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Deja igual lo que una persona escribe de maneras distintas. Sirve para comparar, no para mostrar. */
public final class Parecido {

    private static final Pattern MILES = Pattern.compile("(?<=\\d)[.,](?=\\d{3}(?!\\d))");
    private static final Set<String> VACIAS = Set.of("de", "del", "la", "el", "lo", "los", "las", "para", "por", "con", "en", "y", "x");

    private Parecido() {
    }

    /** Minúsculas, sin tildes ni signos, con un solo espacio. */
    public static String limpiar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ").strip();
    }

    // ponytail: solo abreviaturas comunes; un geocodificador si las direcciones reales vienen más sucias.
    public static String direccion(String texto) {
        return limpiar(texto).replaceAll("\\b(calle|cll|cl)\\b", "cl").replaceAll("\\b(carrera|cra|kra|kr|cr)\\b", "cr")
                .replaceAll("\\b(avenida|av)\\b", "av").replaceAll("\\b(numero|nro|no)\\b", "").replaceAll(" +", " ").strip();
    }

    /**
     * De 0 a 1: cuántas palabras comparten dos ítems, sin mirar orden, plural ni tildes. Es 0 si los números
     * difieren: un tanque de 500 litros no es uno de 2.000.
     */
    public static double items(String a, String b) {
        Set<String> x = palabras(a);
        Set<String> y = palabras(b);
        Set<String> nx = numeros(x);
        Set<String> ny = numeros(y);
        if (!nx.isEmpty() && !ny.isEmpty() && !nx.equals(ny)) {
            return 0;
        }
        Set<String> comunes = new HashSet<>(x);
        comunes.retainAll(y);
        x.addAll(y);
        return x.isEmpty() ? 0 : (double) comunes.size() / x.size();
    }

    // ponytail: plural quitando «s» y «e» finales; un lematizador si los ítems reales lo piden.
    private static Set<String> palabras(String texto) {
        return Pattern.compile(" ").splitAsStream(limpiar(MILES.matcher(texto).replaceAll("")))
                .filter(p -> !p.isEmpty() && !VACIAS.contains(p))
                .map(p -> p.length() > 3 ? p.replaceFirst("e?s?$", "") : p).collect(Collectors.toCollection(HashSet::new));
    }

    private static Set<String> numeros(Set<String> palabras) {
        return palabras.stream().filter(p -> Character.isDigit(p.charAt(0))).collect(Collectors.toSet());
    }
}
