package com.hackcroma.geo.domain;

import java.time.LocalDate;
import java.util.List;

/**
 * El 3W/4W de OCHA: quién (actor, una organización) hace qué (rubro, ítem o tipo de ayuda), dónde (municipio) y
 * cuándo (fechas). Sale de las asignaciones de la plataforma y de las entregas reportadas por los actores. No lleva
 * personas: ni beneficiarios ni seudónimos, solo conteos.
 */
public record TresW(LocalDate desde, LocalDate hasta, String rubro, int ventanaDias, List<Municipio> municipios) {

    /**
     * `lat` y `lon` son el centro DIVIPOLA del municipio; null si el nombre no lleva a uno solo. `valor` es lo
     * asignado (aceptado o en revisión); `entregas`, las entregas reportadas.
     */
    public record Municipio(String municipio, String departamento, Double lat, Double lon, List<String> actores,
                            long valor, int asignaciones, long entregas, LocalDate desde, LocalDate hasta,
                            List<Actividad> actividades, List<Duplicada> duplicadas) {
    }

    /**
     * Una fila del 3W. `fuente` es asignacion (un contrato de la plataforma) o entrega (lo que el actor reportó
     * entregar). En una entrega `que` es el tipo de ayuda, `cantidad` el número de entregas y `valor` null.
     */
    public record Actividad(String quien, String tipoActor, String fuente, String que, String item, long cantidad,
                            String unidad, Long valor, int registros, int enRevision, LocalDate desde, LocalDate hasta) {
    }

    /**
     * Dos actores distintos con el mismo rubro y un ítem parecido para el mismo municipio dentro de la ventana.
     * `alertaId` es la alerta `compra_duplicada_actores` abierta sobre la asignación más nueva, si la hay.
     */
    public record Duplicada(String rubro, String actorPrevio, long asignacionPrevia, String itemPrevio, LocalDate diaPrevio,
                            String actor, long asignacion, String item, LocalDate dia, long dias, Long alertaId) {
    }
}
