package com.hackcroma.demo.domain;

import java.util.List;
import java.util.Map;

/**
 * Un intento de fraude del agente atacante: qué intenta (`tipo` y `variante`), con qué números (`parametros`) y qué
 * regla se propondría si pasara. Es solo datos: lo genera {@link GeneradorIntentos} a partir de la semilla y lo corre
 * el agente contra los servicios de verdad.
 */
public record Intento(int numero, String tipo, String variante, String descripcion, Map<String, Object> parametros,
                      String reglaPropuesta) {

    /**
     * Cómo terminó. FRENADO: una regla lo paró. RETENIDO: quedó en revisión o con una alerta abierta. PASO: salió.
     * ERROR: falló el agente, no el sistema (un intento mal armado); no cuenta a favor ni en contra.
     */
    public enum Clase { FRENADO, RETENIDO, PASO, ERROR }

    /**
     * Lo que pasó de verdad. `regla` es la que frenó (C1, F1, U2…), la alerta que retuvo (sobreprecio, colusion_rojo…)
     * o null si pasó. `resueltos` son los valores que el agente calculó contra el escenario (precio, valor, día…).
     * `pesos` es lo que intentaba sacar.
     */
    public record Desenlace(int numero, String tipo, String variante, String descripcion, Clase clase, String regla,
                            String detalle, List<String> traza, Map<String, Object> parametros, long pesos,
                            String reglaPropuesta, long milisegundos) {
    }
}
