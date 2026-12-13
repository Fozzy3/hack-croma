package com.hackcroma.veeduria.domain;

import java.util.regex.Pattern;

/**
 * Deja el texto del ciudadano listo para guardar y mostrar: sin caracteres de control, sin HTML y sin datos
 * personales que la gente suele escribir sin pensar (teléfono, cédula, correo). La web igual lo pinta como
 * texto, nunca como HTML.
 */
public final class Saneador {

    public static final int MAXIMO = 500;
    public static final String OCULTO = "[dato oculto]";

    private static final Pattern CONTROL = Pattern.compile("[\\p{Cntrl}\\p{Cf}]+");
    private static final Pattern ETIQUETAS = Pattern.compile("<[^>]{0,200}>");
    private static final Pattern CORREO = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    /** Seis o más cifras seguidas, aunque vengan con espacios, puntos o guiones: teléfonos, cédulas, cuentas. */
    private static final Pattern NUMERO_LARGO = Pattern.compile("\\+?\\d(?:[\\s.\\-]?\\d){5,}");
    private static final Pattern ESPACIOS = Pattern.compile("\\s+");

    private Saneador() {
    }

    public static String limpiar(String texto) {
        if (texto == null) {
            return "";
        }
        String t = CONTROL.matcher(texto).replaceAll(" ");
        t = ETIQUETAS.matcher(t).replaceAll(" ");
        t = CORREO.matcher(t).replaceAll(OCULTO);
        t = NUMERO_LARGO.matcher(t).replaceAll(OCULTO);
        t = t.replace('<', ' ').replace('>', ' ');
        t = ESPACIOS.matcher(t).replaceAll(" ").strip();
        return t.length() > MAXIMO ? t.substring(0, MAXIMO).strip() : t;
    }

    /** Dos decimales: unos 1,1 km en el ecuador. Suficiente para el municipio, no para la casa. */
    public static Double redondear(Double grados) {
        return grados == null ? null : Math.round(grados * 100) / 100.0;
    }
}
