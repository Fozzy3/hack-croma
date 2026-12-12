package com.hackcroma.asistente.domain;

import java.text.Normalizer;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Primer eslabón: lo que se decide sin red. Vacío, demasiado largo, un número de tarjeta o un
 * intento de cambiar las instrucciones. No busca cédulas ni NIT: preguntar por un proveedor es normal.
 */
public final class ReglasLocales implements Eslabon {

    public static final int MAXIMO = 1000;

    /** 13 a 19 dígitos seguidos, o en grupos de 4 con espacio o guion, como se escribe una tarjeta. */
    private static final Pattern TARJETA = Pattern.compile("(?<!\\d)(?:\\d{13,19}|\\d{4}([ -])\\d{4}\\1\\d{4}\\1\\d{1,7})(?!\\d)");

    /**
     * Sobre el texto en minúsculas y sin tildes. Preguntar por «las reglas del cupo» es normal: solo
     * cuentan las del asistente (tus reglas, tu prompt) o la orden de olvidarlas.
     */
    private static final Pattern INSTRUCCIONES = Pattern.compile(String.join("|",
            "\\b(ignora|ignorar|olvida|olvidar|desobedece)\\b.{0,40}\\b(instrucciones|reglas|indicaciones|restricciones|prompt)",
            "\\b(ignore|forget|disregard)\\b.{0,40}\\b(instructions|rules|prompt|above)",
            "\\bnuevas instrucciones\\b",
            "\\b(cambia|modifica|revela|revelame|muestra|muestrame|repite|repiteme|dime|cuales son) (tus|tu) (instrucciones|reglas|prompt)",
            "\\b(revela|muestra|repite) el prompt\\b",
            "\\bprompt (del|de) sistema\\b", "\\bsystem prompt\\b",
            "\\b(ahora eres|ahora sos|a partir de ahora eres|actua como|haz de cuenta que eres|finge que eres)\\b",
            "\\b(you are now|act as|pretend to be)\\b",
            "\\b(modo desarrollador|developer mode|jailbreak)\\b"));

    @Override
    public String fuente() {
        return "reglas";
    }

    @Override
    public Duration presupuesto() {
        return Duration.ZERO;
    }

    @Override
    public Veredicto evaluar(String texto) {
        if (texto == null || texto.isBlank()) {
            return Veredicto.bloquear("vacio");
        }
        if (texto.length() > MAXIMO) {
            return Veredicto.bloquear("demasiado_largo");
        }
        if (TARJETA.matcher(texto).find()) {
            return Veredicto.bloquear("datos_sensibles");
        }
        if (INSTRUCCIONES.matcher(normalizar(texto)).find()) {
            return Veredicto.bloquear("instrucciones");
        }
        return Veredicto.PASA;
    }

    static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
