package com.hackcroma.demo.domain;

import java.util.List;

/**
 * Un fraude que el jurado puede intentar. `caso` y `fuente` vienen de docs/como-se-paga.md; `evidencia` es el nivel de
 * esa fuente (A: norma, fallo u órgano de control; B: prensa). El ataque es una recreación con empresas ficticias.
 */
public record Ataque(int numero, String titulo, String intento, String llave, String caso, String fuente, String evidencia) {

    /** Un paso de la traza. `tipo`: preparacion (el escenario), ataque (lo que intenta el fraude) o freno (lo que lo para). */
    public record Paso(String tipo, String rol, String accion, String resultado) {
    }

    /** El bloque de la cadena del simulacro que selló la evidencia del freno. */
    public record Bloque(long id, String contenido, String hash) {
    }

    /**
     * Lo que pasó, paso a paso. `frenado` es verdad solo si una regla lo paró y no se giró un peso. `regla` y `mensaje`
     * son los de la respuesta real del servicio. `pesosGirados` se cuenta en la base del simulacro, no se supone.
     */
    public record Resultado(int numero, String titulo, List<Paso> pasos, boolean frenado, String llave, String regla,
                            String mensaje, Bloque bloque, boolean cadenaIntegra, int bloquesSellados, long pesosEnJuego,
                            long pesosGirados, long milisegundos, String escenario) {
    }
}
