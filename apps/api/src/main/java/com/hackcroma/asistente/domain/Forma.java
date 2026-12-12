package com.hackcroma.asistente.domain;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Recorte defensivo por canal. El prompt ya pide la forma; esto cubre cuando el modelo no obedece,
 * sobre todo en voz, donde un asterisco o una lista se leen en voz alta.
 */
public final class Forma {

    public static final int FRASES_VOZ = 3;

    private static final Pattern VINETA = Pattern.compile("(?m)^\\s*(?:[-*•+]|\\d{1,2}[.)])\\s+");
    private static final Pattern PESOS = Pattern.compile("\\$\\s?(\\d+(?:[.,]\\d+)*)");
    private static final Pattern FIN_DE_FRASE = Pattern.compile("(?<=[.!?])\\s+");

    private Forma() {
    }

    public static String ajustar(Canal canal, String texto) {
        String limpio = texto == null ? "" : texto.strip();
        return switch (canal) {
            case VOZ -> paraVoz(limpio);
            case TELEGRAM -> sinMarkdown(limpio);
            case WEB -> limpio;
        };
    }

    /** Texto corrido, sin símbolos y con a lo sumo tres frases. */
    static String paraVoz(String texto) {
        String s = VINETA.matcher(texto).replaceAll("");
        s = PESOS.matcher(s).replaceAll("$1 pesos");
        s = s.replace("%", " por ciento").replaceAll("[*_#`>|~\\[\\](){}$•]", "");
        String corrido = Arrays.stream(s.split("\\R"))
                .map(String::strip)
                .filter(l -> !l.isEmpty())
                .map(l -> l.matches(".*[.!?:;,]$") ? l : l + ".")
                .collect(Collectors.joining(" "))
                .replaceAll(":\\s*$", ".")
                .replaceAll("\\s{2,}", " ")
                .strip();
        return Arrays.stream(FIN_DE_FRASE.split(corrido)).limit(FRASES_VOZ).collect(Collectors.joining(" "));
    }

    /** Telegram va en texto plano: las marcas de Markdown se verían tal cual. */
    static String sinMarkdown(String texto) {
        return texto.replaceAll("(\\*\\*|__|`)", "").replaceAll("(?m)^#{1,6}\\s*", "").replaceAll("(?m)^\\s*\\*\\s+", "- ");
    }
}
