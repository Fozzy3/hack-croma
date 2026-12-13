package com.hackcroma.veeduria.domain;

/**
 * El municipio de un reporte. `lat`/`lon` son el centro del municipio (para el mapa), no el punto del
 * ciudadano. `resolucion` dice cómo se supo: por polígono (PostGIS), por el centro más cercano o porque la
 * persona escribió el nombre.
 */
public record Ubicacion(String municipio, String departamento, double lat, double lon, String resolucion) {

    public static final String POLIGONO = "poligono";
    public static final String CENTROIDE = "centroide";
    public static final String DECLARADO = "declarado";

    /** Como lo escriben las asignaciones: «Pereira, Risaralda». */
    public String nombre() {
        return departamento.isBlank() ? municipio : municipio + ", " + departamento;
    }
}
