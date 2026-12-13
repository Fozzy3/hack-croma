package com.hackcroma.ai.domain;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Tapa datos personales antes de que un texto salga hacia el modelo de IA (docs/legal.md: a DeepInfra no se envían
 * datos personales). Es determinista, sin modelo: mismas entradas, misma salida.
 *
 * <p>Reglas, en este orden:
 * <ol>
 *   <li>Correo electrónico → {@code [EMAIL]}.</li>
 *   <li>Cédula → {@code [CEDULA]}, solo si va detrás de una palabra que la anuncia: «cédula», «C.C.», «CC», «C.E.»,
 *       «T.I.», «documento de identidad», «identificación», «pasaporte» (con «No.», «número», «#» o «:» opcionales).
 *       Un número suelto no se toca: puede ser un NIT, un valor o parte de un CUFE.</li>
 *   <li>Teléfono → {@code [TEL]}: con indicativo (+57 o 0057); celular con separadores (300 123 4567, 300-123-4567,
 *       (300) 123 4567); celular de 10 dígitos pegados que empieza por 30–35, salvo que cerca diga $, valor, total,
 *       monto, precio, pesos, COP o NIT; y cualquier número de 7 a 10 dígitos detrás de «tel», «cel», «celular»,
 *       «teléfono», «móvil», «fijo» o «WhatsApp».</li>
 * </ol>
 *
 * <p>Lo que se queda a propósito: NIT (900.123.456-7 o 900123456-7), valores con puntos (35.000.000), CUFE (96
 * hexadecimales), fechas y números de factura. El precio de no tocar números sueltos: una cédula escrita sin
 * palabra que la anuncie pasa. Es el riesgo que se acepta para no dañar lo que la IA sí necesita leer.
 */
public final class RedactorPii {

    public static final String CEDULA = "[CEDULA]";
    public static final String TEL = "[TEL]";
    public static final String EMAIL = "[EMAIL]";

    private static final Pattern CORREO = Pattern.compile(
            "(?<![\\p{L}\\p{N}._%+-])[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+)*\\.\\p{L}{2,}");

    /** La palabra que anuncia el documento; las siglas van en mayúscula para no confundir «ce» o «ti» con texto. */
    private static final Pattern CEDULA_CON_PALABRA = Pattern.compile(
            "(?<![\\p{L}\\p{N}])((?i:c[ée]dula(?:\\s+de\\s+(?:ciudadan[íi]a|extranjer[íi]a))?|documento\\s+de\\s+identidad"
                    + "|identificaci[óo]n|pasaporte)|(?:C\\.?\\s?C|C\\.?\\s?E|T\\.?\\s?I)\\.?)"
                    + "(\\s*(?:(?i:es|n[o°º]|n[úu]m(?:ero)?)\\.?|#)?\\s*:?\\s*)"
                    + "(\\d{1,3}(?:[.\\s]\\d{3}){1,3}|\\d{6,10})(?![\\d-]|[.\\s]\\d)");

    private static final Pattern TEL_INDICATIVO = Pattern.compile(
            "(?<![\\p{L}\\p{N}])(?:\\+\\s?57|0057)[\\s.-]*\\(?\\d{3}\\)?[\\s.-]*\\d{3}[\\s.-]*\\d{4}(?!\\d)");

    private static final Pattern CELULAR_SEPARADO = Pattern.compile(
            "(?<![\\p{L}\\p{N}.,$])(?:\\(3[0-5]\\d\\)\\s?|3[0-5]\\d[\\s-])\\d{3}[\\s-]?\\d{4}(?![\\p{L}\\p{N}]|[.,]\\d)");

    private static final Pattern CELULAR_PEGADO = Pattern.compile(
            "(?<![\\p{L}\\p{N}.,$])3[0-5]\\d{8}(?![\\p{L}\\p{N}]|[.,]\\d)");

    private static final Pattern TEL_CON_PALABRA = Pattern.compile(
            "(?<![\\p{L}\\p{N}])((?i:tel(?:[ée]fono)?s?|cel(?:ular)?|m[óo]vil|fijo|whats?app|contacto)\\.?"
                    + "\\s*(?:(?i:n[o°º])\\.?|#)?\\s*:?\\s*)"
                    + "(\\(?\\d[\\d\\s().-]{5,14}\\d)(?![\\d-])");

    /** Lo que, cerca de un número de 10 dígitos, dice que es plata o un NIT y no un celular. */
    private static final Pattern ES_VALOR = Pattern.compile(
            "(?i)(\\$|\\b(?:valor|total|monto|precio|pesos|cop|nit))[^\\p{L}\\p{N}]*$");
    private static final Pattern ES_VALOR_DESPUES = Pattern.compile("(?i)^\\s*(pesos|cop|millones|mil)\\b");

    private RedactorPii() {
    }

    public static String redactar(String texto) {
        if (texto == null || texto.isEmpty()) {
            return texto;
        }
        String s = CORREO.matcher(texto).replaceAll(EMAIL);
        s = CEDULA_CON_PALABRA.matcher(s).replaceAll(m -> Matcher.quoteReplacement(m.group(1) + m.group(2) + CEDULA));
        s = TEL_INDICATIVO.matcher(s).replaceAll(TEL);
        s = TEL_CON_PALABRA.matcher(s).replaceAll(m -> digitos(m.group(2)) >= 7 && digitos(m.group(2)) <= 12
                ? Matcher.quoteReplacement(m.group(1) + TEL) : Matcher.quoteReplacement(m.group()));
        s = reemplazarSiNoEsValor(CELULAR_SEPARADO, s);
        return reemplazarSiNoEsValor(CELULAR_PEGADO, s);
    }

    /** Los mensajes tal cual, con el contenido tapado. */
    public static List<ChatMessage> redactar(List<ChatMessage> mensajes) {
        return mensajes.stream().map(m -> new ChatMessage(m.role(), redactar(m.content()))).toList();
    }

    public static List<String> redactarTodos(List<String> textos) {
        return textos.stream().map(t -> redactar(t)).toList();
    }

    private static String reemplazarSiNoEsValor(Pattern patron, String s) {
        Matcher m = patron.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String antes = s.substring(Math.max(0, m.start() - 16), m.start());
            String despues = s.substring(m.end(), Math.min(s.length(), m.end() + 12));
            boolean valor = ES_VALOR.matcher(antes).find() || ES_VALOR_DESPUES.matcher(despues).find();
            m.appendReplacement(out, Matcher.quoteReplacement(valor ? m.group() : TEL));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static long digitos(String s) {
        return s.chars().filter(Character::isDigit).count();
    }
}
