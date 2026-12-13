package com.hackcroma.cupo.domain;

import com.hackcroma.shared.Parecido;

/**
 * Dos actores distintos que compran lo mismo para el mismo municipio en pocos días: el 3W de OCHA («quién hace qué
 * dónde») lo usa para coordinar, aquí además abre la alerta {@link #TIPO}. Mismo rubro, mismo municipio y el ítem
 * normalizado comparte al menos la mitad de sus palabras ({@link Parecido#items}). La ventana en días es configurable
 * (`tres-w.ventana-dias`). Es un riesgo de duplicidad, no una prueba: puede ser una compra coordinada.
 */
public final class CompraDuplicada {

    public static final String TIPO = "compra_duplicada_actores";
    /** El tipo que usaban las alertas viejas; se sigue mostrando con la misma etiqueta. */
    public static final String TIPO_ANTERIOR = "posible_duplicidad_entre_actores";
    public static final double UMBRAL_ITEM = 0.5;

    private CompraDuplicada() {
    }

    /** Ítems que comparten la mitad o más de sus palabras (sin tildes, plurales ni palabras vacías). */
    public static boolean parecidos(String itemA, String itemB) {
        return Parecido.items(itemA, itemB) >= UMBRAL_ITEM;
    }

    /** «Pereira» y «Pereira, Risaralda» son el mismo sitio; Armenia de Quindío y la de Antioquia, no. */
    public static boolean mismoLugar(String a, String b) {
        String[] x = a.split(",", 2);
        String[] y = b.split(",", 2);
        return Parecido.limpiar(x[0]).equals(Parecido.limpiar(y[0]))
                && (x.length < 2 || y.length < 2 || Parecido.limpiar(x[1]).equals(Parecido.limpiar(y[1])));
    }

    /** La evidencia nombra a las dos organizaciones, nunca a personas. */
    public static String evidencia(String actorNuevo, String itemNuevo, String municipio, String valorNuevo,
                                   String actorPrevio, String itemPrevio, long asignacionPrevia, String diaPrevio,
                                   String valorPrevio, String rubro, int ventanaDias) {
        return ("Compra duplicada entre actores en %s (rubro %s): %s ya contrató «%s» el %s por %s (asignación #%d) y "
                + "ahora %s pide «%s» por %s, dentro de %d días. Coordinar antes de pagar dos veces lo mismo.")
                .formatted(municipio, rubro, actorPrevio, itemPrevio, diaPrevio, valorPrevio, asignacionPrevia,
                        actorNuevo, itemNuevo, valorNuevo, ventanaDias);
    }
}
