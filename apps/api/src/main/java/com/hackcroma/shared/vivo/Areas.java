package com.hackcroma.shared.vivo;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Qué parte de la pantalla cambió, según cómo empieza el texto del bloque sellado (ver las llamadas a
 * Movimientos.sellar). Lo que no se reconoce cae en «cadena»: igual llega el aviso y la cadena se refresca.
 */
final class Areas {

    private static final Pattern NUMERO = Pattern.compile("#(\\d+)");

    private Areas() {
    }

    static String de(String contenido) {
        String c = contenido == null ? "" : contenido.strip().toLowerCase(Locale.ROOT);
        if (c.startsWith("alerta")) {
            return "alertas";
        }
        if (c.startsWith("factura") || c.startsWith("recibido") || c.startsWith("radar")) {
            return "facturas";
        }
        if (c.startsWith("proveedor") || c.startsWith("política de proveedores") || c.startsWith("colusión")
                || c.startsWith("reputación")) {
            return "proveedores";
        }
        if (c.startsWith("llamada") || c.startsWith("sorteo")) {
            return "llamadas";
        }
        if (c.startsWith("lote de entregas") || c.startsWith("zona de ayuda")) {
            return "beneficiarios";
        }
        if (c.startsWith("veeduria")) {
            return "veeduria";
        }
        if (c.startsWith("actor") || c.startsWith("compromiso") || c.startsWith("rubro") || c.startsWith("puntos")
                || c.startsWith("asignación")) {
            return "cupo";
        }
        return "cadena";
    }

    /** El primer «#n» del texto: el registro del que habla el bloque. Null si no trae ninguno. */
    static Long id(String contenido) {
        Matcher m = NUMERO.matcher(contenido == null ? "" : contenido);
        return m.find() ? Long.valueOf(m.group(1)) : null;
    }
}
