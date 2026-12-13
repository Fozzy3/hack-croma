package com.hackcroma.veeduria.domain;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Qué cuenta el ciudadano. Se clasifica con palabras clave, sin IA: funciona sin red y se puede explicar.
 * El orden importa: «me cobraron por el mercado que llegó incompleto» es un cobro indebido.
 */
public enum TipoReporte {

    COBRO_INDEBIDO("Cobro indebido", List.of(
            "cobr", "me pidieron plata", "nos pidieron plata", "pidieron dinero", "pidieron plata", "toco pagar",
            "tocaba pagar", "hay que pagar", "nos hicieron pagar", "me hicieron pagar", "vendian", "vendieron",
            "venden las ayudas", "venden los mercados", "cuota", "soborno", "coima")),
    MALA_CALIDAD("Mala calidad", List.of(
            "mala calidad", "malisim", "mal estado", "danad", "podrid", "vencid", "rota", "rotas", "roto", "rotos",
            "agrietad", "goter", "no sirve", "no sirven", "se cayo", "se cayeron", "se rompio", "se rompieron",
            "olia mal", "huele mal", "contaminad", "inservible", "defectuos", "de segunda")),
    INCOMPLETO("Llegó incompleto", List.of(
            "incomplet", "no llego complet", "no llegaron complet", "falt", "solo llego", "solo llegaron", "solamente llego", "solo nos dieron",
            "solo dieron", "la mitad", "menos de", "no alcanzo", "no alcanzaron", "poquit", "unos pocos",
            "no completo", "medio mercado")),
    NO_LLEGO("No llegó", List.of(
            "no llego", "no han llegado", "no ha llegado", "nunca llego", "nunca llegaron", "no llegaron",
            "no ha venido", "no han venido", "nadie vino", "nadie ha venido", "no recibimos", "no he recibido",
            "no hemos recibido", "no nos dieron", "no nos han dado", "no entregaron", "no han entregado",
            "nada de nada", "no llega", "no llegan", "sin ayuda", "ninguna ayuda", "olvidados", "abandonados")),
    OTRO("Otro", List.of());

    private static final Pattern MARCAS = Pattern.compile("\\p{M}");
    private static final Pattern NO_LETRAS = Pattern.compile("[^a-z0-9]+");

    public final String nombre;
    private final List<String> claves;

    TipoReporte(String nombre, List<String> claves) {
        this.nombre = nombre;
        this.claves = claves;
    }

    /** Como va en la base y en el JSON: no_llego, incompleto, mala_calidad, cobro_indebido, otro. */
    public String codigo() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static TipoReporte clasificar(String texto) {
        String t = " " + normalizar(texto) + " ";
        for (TipoReporte tipo : values()) {
            for (String clave : tipo.claves) {
                // Cada clave empieza en el borde de una palabra: «cobr» encuentra «cobraron», no «descobrar».
                if (t.contains(" " + clave)) {
                    return tipo;
                }
            }
        }
        // «En mi vereda nada» sin verbo: si no dijo otra cosa, es que no llegó.
        return t.contains(" nada ") ? NO_LLEGO : OTRO;
    }

    public static TipoReporte deCodigo(String codigo) {
        for (TipoReporte tipo : values()) {
            if (tipo.codigo().equals(codigo)) {
                return tipo;
            }
        }
        return OTRO;
    }

    /** Sin tildes, en minúsculas y con un espacio entre palabras. «No llegó NADA!» → «no llego nada». */
    public static String normalizar(String texto) {
        String sinTildes = MARCAS.matcher(Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)).replaceAll("");
        return NO_LETRAS.matcher(sinTildes.toLowerCase(Locale.ROOT)).replaceAll(" ").strip();
    }
}
