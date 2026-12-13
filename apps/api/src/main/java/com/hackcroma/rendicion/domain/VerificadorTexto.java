package com.hackcroma.rendicion.domain;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Comprueba que cada cifra de un guion esté en los hechos. Sin modelo y sin red: mismas entradas, misma salida.
 *
 * <p><b>Qué cuenta como cifra.</b> Todo número escrito con dígitos (también pegado a letras: «V24» es 24), con o sin
 * «$», puntos de miles, coma decimal, «%», «por ciento», escala («mil», «millones», «mil millones», «billones», «M»)
 * y «pesos»; los números escritos en palabras de «cero» a «noventa y nueve», «cien» y su escala («doce millones»);
 * los NIT («NIT 900.123.456-7», «900123456-7») y las fechas («10 de agosto de 2026», «10/08/2026», «2026-08-10»).
 * «Un» y «una» no cuentan: son artículos casi siempre.
 *
 * <p><b>Cómo se compara.</b> Cada cifra pasa a una forma canónica y se busca en el conjunto de las cifras de los
 * hechos, que sale de recorrer el JSON: los valores numéricos tal cual y, en los textos, lo que este mismo extractor
 * encuentra. Así «$ 1.234 millones», «1.234 millones de pesos» y 1234000000 son la misma cifra; «35 %» y «35 por
 * ciento» son 35; «1,2 billones» es 1200000000000.
 *
 * <p><b>Regla estricta de redondeo.</b> No hay tolerancia: «35 %» solo pasa si los hechos dicen 35 (o 35,0). Quien
 * arma los hechos pone también la forma redondeada que se puede decir en voz alta (por ejemplo {@code valor_texto:
 * "1.235 millones de pesos"} junto al valor exacto). La unidad no se compara: 35 en los hechos deja pasar «35 %» y
 * «35 contratos». Es el precio de no adivinar a qué campo se refiere cada frase.
 *
 * <p><b>Separadores.</b> Uso colombiano: punto de miles y coma decimal. Un punto seguido de grupos de exactamente
 * tres dígitos es de miles («1.234» = 1234); si no, es decimal («2.5» = 2,5). Una coma es decimal, salvo en grupos
 * de miles repetidos («1,234,567»).
 *
 * <p><b>Fechas.</b> Una fecha sin año («10 de agosto») pasa si algún hecho tiene ese día y mes. El año de una fecha
 * de los hechos también vale como número suelto («en 2026»).
 */
public final class VerificadorTexto {

    /** Una cifra encontrada: lo que dice el texto, de qué tipo es y su forma canónica. */
    public record Cifra(String texto, String tipo, String canonica) {
    }

    /** Frase descartada y las cifras que no aparecen en los hechos. */
    public record Rechazo(String frase, List<String> cifras, String motivo) {
    }

    /** El texto que queda (solo frases verificadas), las frases aceptadas y las descartadas. */
    public record Resultado(String texto, List<String> aceptadas, List<Rechazo> rechazadas, List<Cifra> cifras) {

        public boolean limpio() {
            return rechazadas.isEmpty();
        }
    }

    public static final String NUMERO = "numero";
    public static final String PORCENTAJE = "porcentaje";
    public static final String DINERO = "dinero";
    public static final String NIT = "nit";
    public static final String FECHA = "fecha";

    private static final List<String> MESES = List.of("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre");

    private static final String MES = "(enero|febrero|marzo|abril|mayo|junio|julio|agosto|septiembre|setiembre|octubre"
            + "|noviembre|diciembre)";

    private static final Pattern FECHA_PALABRAS = Pattern.compile(
            "(?iu)(?<!\\d)(\\d{1,2})\\s+de\\s+" + MES + "(?:\\s+(?:de|del)\\s+(\\d{4}))?(?!\\d)");
    private static final Pattern FECHA_BARRAS = Pattern.compile("(?<!\\d)(\\d{1,2})/(\\d{1,2})/(\\d{4})(?!\\d)");
    private static final Pattern FECHA_ISO = Pattern.compile("(?<!\\d)(\\d{4})-(\\d{2})-(\\d{2})(?!\\d)");

    /** Con la palabra NIT delante, o con el dígito de verificación detrás. */
    private static final Pattern NIT_PALABRA = Pattern.compile(
            "(?iu)\\bnit\\b\\.?\\s*(?:n[o°º]\\.?|n[úu]mero)?\\s*:?\\s*(\\d{1,3}(?:\\.\\d{3}){2}|\\d{8,10})(?:\\s*-\\s*\\d)?(?!\\d)");
    private static final Pattern NIT_DIGITO = Pattern.compile(
            "(?<![\\d.])([89]\\d{2}\\.\\d{3}\\.\\d{3}|[89]\\d{8})\\s*-\\s*\\d(?!\\d)");

    private static final String ESCALA = "((?iu:mil\\s+millones|millones|mill[oó]n|billones|bill[oó]n|mil)|MM|M)";

    private static final Pattern NUMERO_DIGITOS = Pattern.compile(
            "(\\$\\s*)?(\\d+(?:[.,]\\d+)*)"
                    + "(?:\\s*" + ESCALA + "(?![\\p{L}]))?"
                    + "(\\s*(?:%|por\\s*ciento(?![\\p{L}])))?"
                    + "(\\s*(?:de\\s+)?pesos(?![\\p{L}]))?");

    private static final Map<String, Integer> UNIDADES = Map.ofEntries(
            Map.entry("cero", 0), Map.entry("dos", 2), Map.entry("tres", 3), Map.entry("cuatro", 4),
            Map.entry("cinco", 5), Map.entry("seis", 6), Map.entry("siete", 7), Map.entry("ocho", 8),
            Map.entry("nueve", 9), Map.entry("diez", 10), Map.entry("once", 11), Map.entry("doce", 12),
            Map.entry("trece", 13), Map.entry("catorce", 14), Map.entry("quince", 15), Map.entry("dieciseis", 16),
            Map.entry("diecisiete", 17), Map.entry("dieciocho", 18), Map.entry("diecinueve", 19), Map.entry("veinte", 20),
            Map.entry("veintiuno", 21), Map.entry("veintidos", 22), Map.entry("veintitres", 23),
            Map.entry("veinticuatro", 24), Map.entry("veinticinco", 25), Map.entry("veintiseis", 26),
            Map.entry("veintisiete", 27), Map.entry("veintiocho", 28), Map.entry("veintinueve", 29),
            Map.entry("treinta", 30), Map.entry("cuarenta", 40), Map.entry("cincuenta", 50), Map.entry("sesenta", 60),
            Map.entry("setenta", 70), Map.entry("ochenta", 80), Map.entry("noventa", 90), Map.entry("cien", 100));

    private static final Map<String, Integer> SUELTAS = Map.ofEntries(Map.entry("uno", 1), Map.entry("una", 1),
            Map.entry("un", 1), Map.entry("dos", 2), Map.entry("tres", 3), Map.entry("cuatro", 4), Map.entry("cinco", 5),
            Map.entry("seis", 6), Map.entry("siete", 7), Map.entry("ocho", 8), Map.entry("nueve", 9));

    /** Se busca sobre el texto sin tildes (misma longitud que el original: NFD y se quitan solo las marcas). */
    private static final Pattern NUMERO_PALABRAS = Pattern.compile(
            "(?iu)(?<![\\p{L}])(" + String.join("|", UNIDADES.keySet().stream().sorted((a, b) -> b.length() - a.length()).toList())
                    + ")(?:\\s+y\\s+(uno|una|un|dos|tres|cuatro|cinco|seis|siete|ocho|nueve))?(?![\\p{L}])"
                    + "(?:\\s+(mil\\s+millones|millones|millon|billones|billon|mil)(?![\\p{L}]))?"
                    + "(\\s*(?:%|por\\s*ciento(?![\\p{L}])))?");

    private static final Pattern FRASES = Pattern.compile("(?<=[.!?…])\\s+(?=\\S)");

    private VerificadorTexto() {
    }

    // ─── extraer ───

    /** Todas las cifras del texto, en orden de aparición. */
    public static List<Cifra> extraer(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        TreeMap<Integer, Cifra> cifras = new TreeMap<>();   // por posición: así salen en orden de aparición
        boolean[] usado = new boolean[texto.length()];

        Matcher m = FECHA_PALABRAS.matcher(texto);
        while (m.find()) {
            int mes = MESES.indexOf(m.group(2).toLowerCase(Locale.ROOT).replace("setiembre", "septiembre")) + 1;
            agregarFecha(cifras, usado, m, m.group(3), mes, Integer.parseInt(m.group(1)));
        }
        m = FECHA_BARRAS.matcher(texto);
        while (m.find()) {
            if (!tocado(usado, m.start(), m.end())) {
                agregarFecha(cifras, usado, m, m.group(3), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
            }
        }
        m = FECHA_ISO.matcher(texto);
        while (m.find()) {
            if (!tocado(usado, m.start(), m.end())) {
                agregarFecha(cifras, usado, m, m.group(1), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
            }
        }
        for (Pattern p : List.of(NIT_PALABRA, NIT_DIGITO)) {
            m = p.matcher(texto);
            while (m.find()) {
                if (!tocado(usado, m.start(), m.end())) {
                    String digitos = m.group(1).replaceAll("\\D", "");
                    marcar(usado, m.start(), m.end());
                    cifras.put(m.start(), new Cifra(m.group().strip(), NIT, "nit:" + digitos.substring(0, Math.min(9, digitos.length()))));
                }
            }
        }
        m = NUMERO_DIGITOS.matcher(texto);
        while (m.find()) {
            if (tocado(usado, m.start(2), m.end(2))) {
                continue;
            }
            BigDecimal valor = numero(m.group(2));
            if (m.group(3) != null) {
                valor = valor.multiply(escala(m.group(3)));
            }
            String tipo = m.group(4) != null ? PORCENTAJE : m.group(1) != null || m.group(5) != null ? DINERO : NUMERO;
            marcar(usado, m.start(), m.end());
            cifras.put(m.start(), new Cifra(m.group().strip(), tipo, canonica(valor)));
        }
        String plano = sinTildes(texto);
        m = NUMERO_PALABRAS.matcher(plano);
        while (m.find()) {
            if (tocado(usado, m.start(), m.end())) {
                continue;
            }
            int base = UNIDADES.get(m.group(1).toLowerCase(Locale.ROOT));
            if (m.group(2) != null) {
                if (base < 30 || base % 10 != 0) {
                    continue;   // «doce y dos» no es un número: se deja como dos palabras sueltas
                }
                base += SUELTAS.get(m.group(2).toLowerCase(Locale.ROOT));
            }
            BigDecimal valor = BigDecimal.valueOf(base);
            if (m.group(3) != null) {
                valor = valor.multiply(escala(m.group(3)));
            }
            marcar(usado, m.start(), m.end());
            cifras.put(m.start(), new Cifra(texto.substring(m.start(), m.end()).strip(), m.group(4) != null ? PORCENTAJE : NUMERO,
                    canonica(valor)));
        }
        return List.copyOf(cifras.values());
    }

    // ─── hechos ───

    /**
     * Las formas canónicas de todas las cifras de los hechos: números, textos (con el mismo extractor), listas y
     * mapas anidados. Las claves no cuentan: el nombre de un campo no es un dato.
     */
    public static Set<String> permitidas(Object hechos) {
        Set<String> out = new LinkedHashSet<>();
        recorrer(hechos, out);
        return out;
    }

    private static void recorrer(Object nodo, Set<String> out) {
        switch (nodo) {
            case null -> {
            }
            case Map<?, ?> mapa -> mapa.values().forEach(v -> recorrer(v, out));
            case Collection<?> lista -> lista.forEach(v -> recorrer(v, out));
            case Boolean b -> {
            }
            case Number n -> out.add(canonica(new BigDecimal(n.toString())));
            case CharSequence s -> {
                for (Cifra c : extraer(s.toString())) {
                    out.add(c.canonica());
                    if (FECHA.equals(c.tipo()) && c.canonica().length() == "fecha:2026-08-10".length()) {
                        out.add("fecha:" + c.canonica().substring(11));          // el día y el mes, sin año
                        out.add(c.canonica().substring(6, 10).replaceFirst("^0+", ""));   // el año suelto
                    }
                }
            }
            default -> recorrer(nodo.toString(), out);
        }
    }

    // ─── verificar ───

    /** Frase por frase: la que trae una cifra que no está en los hechos se descarta, con el motivo. */
    public static Resultado verificar(String guion, Object hechos) {
        Set<String> permitidas = permitidas(hechos);
        List<String> aceptadas = new ArrayList<>();
        List<Rechazo> rechazadas = new ArrayList<>();
        List<Cifra> todas = new ArrayList<>();
        for (String frase : frases(guion)) {
            List<Cifra> cifras = extraer(frase);
            todas.addAll(cifras);
            List<String> desconocidas = cifras.stream().filter(c -> !permitidas.contains(c.canonica()))
                    .map(Cifra::texto).toList();
            if (desconocidas.isEmpty()) {
                aceptadas.add(frase);
            } else {
                rechazadas.add(new Rechazo(frase, desconocidas, (desconocidas.size() == 1
                        ? "la cifra «%s» no está en los hechos" : "las cifras «%s» no están en los hechos")
                        .formatted(String.join("», «", desconocidas))));
            }
        }
        return new Resultado(String.join(" ", aceptadas), List.copyOf(aceptadas), List.copyOf(rechazadas), List.copyOf(todas));
    }

    /** Parte en frases por «.», «!», «?» o «…» seguidos de espacio. «1.234» no parte: no lleva espacio. */
    public static List<String> frases(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (String f : FRASES.split(texto.strip().replaceAll("\\s+", " "))) {
            if (!f.isBlank()) {
                out.add(f.strip());
            }
        }
        return out;
    }

    // ─── utilidades ───

    /** «1.234.567» = 1234567; «1,5» = 1.5; «1.234,5» = 1234.5; «2.5» = 2.5; «1,234,567» = 1234567. */
    static BigDecimal numero(String s) {
        String limpio;
        boolean punto = s.indexOf('.') >= 0;
        boolean coma = s.indexOf(',') >= 0;
        if (punto && coma) {
            limpio = s.lastIndexOf(',') > s.lastIndexOf('.') ? s.replace(".", "").replace(',', '.') : s.replace(",", "");
        } else if (punto) {
            // Grupos de tres = miles; un solo punto en otra posición = decimal; lo demás, miles mal escritos.
            limpio = s.matches("\\d{1,3}(\\.\\d{3})+") || s.chars().filter(c -> c == '.').count() > 1 ? s.replace(".", "") : s;
        } else if (coma) {
            limpio = s.matches("\\d{1,3}(,\\d{3}){2,}") ? s.replace(",", "")
                    : s.chars().filter(c -> c == ',').count() == 1 ? s.replace(',', '.') : s.replace(",", "");
        } else {
            limpio = s;
        }
        return new BigDecimal(limpio);
    }

    static BigDecimal escala(String palabra) {
        String p = sinTildes(palabra).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if ("M".equals(palabra) || "MM".equals(palabra)) {
            return BigDecimal.valueOf(1_000_000);
        }
        return switch (p) {
            case "mil" -> BigDecimal.valueOf(1_000);
            case "millon", "millones" -> BigDecimal.valueOf(1_000_000);
            case "mil millones" -> BigDecimal.valueOf(1_000_000_000);
            case "billon", "billones" -> BigDecimal.valueOf(1_000_000_000_000L);
            default -> BigDecimal.ONE;
        };
    }

    static String canonica(BigDecimal valor) {
        return valor.signum() == 0 ? "0" : valor.stripTrailingZeros().toPlainString();
    }

    private static void agregarFecha(TreeMap<Integer, Cifra> cifras, boolean[] usado, Matcher m, String anio, int mes, int dia) {
        if (mes < 1 || mes > 12 || dia < 1 || dia > 31) {
            return;   // no es una fecha: que lo lean los números
        }
        marcar(usado, m.start(), m.end());
        String mesDia = "%02d-%02d".formatted(mes, dia);
        cifras.put(m.start(), new Cifra(m.group().strip(), FECHA, "fecha:" + (anio == null ? mesDia : anio + "-" + mesDia)));
    }

    private static boolean tocado(boolean[] usado, int desde, int hasta) {
        for (int i = desde; i < hasta; i++) {
            if (usado[i]) {
                return true;
            }
        }
        return false;
    }

    private static void marcar(boolean[] usado, int desde, int hasta) {
        for (int i = desde; i < hasta; i++) {
            usado[i] = true;
        }
    }

    /** NFD y sin marcas: «millón» → «millon». Las letras con tilde pasan a dos caracteres y luego a uno: misma longitud. */
    private static String sinTildes(String texto) {
        StringBuilder out = new StringBuilder(texto.length());
        for (char c : texto.toCharArray()) {
            String d = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD);
            out.append(d.isEmpty() ? c : d.charAt(0));
        }
        return out.toString();
    }
}
