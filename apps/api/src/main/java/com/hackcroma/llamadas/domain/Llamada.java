package com.hackcroma.llamadas.domain;

/**
 * `respuesta` es si, no, incompleto, no_sabe o no_contesta; null mientras no contesten.
 *
 * La llamada pregunta un hecho (`pregunta`): cuántos llegaron y, si la factura lo dice, un atributo. Lo
 * esperado (`cantidadEsperada`, `atributoEsperado`) va null mientras no contesten, para que no se filtre a
 * quien responde. `veredicto` (confirmado, entrega_incompleta, atributo_distinto o no_recibio) es null si
 * no dijo la cantidad. `familiasMismoTelefono`: cuántas familias tienen el mismo teléfono de contacto
 * (comparado por HMAC; 0 si no hay teléfono). `pidioPersona`: quiere que le hable una persona.
 */
public record Llamada(long id, long facturaId, boolean simulada, String respuesta, String familia, String pregunta,
                      Long cantidadEsperada, Long cantidadReportada, String atributoTipo, String atributoEsperado,
                      String atributoReportado, String veredicto, int familiasMismoTelefono, boolean pidioPersona) {

    /**
     * Lo que necesita el celular para sonar. `agente` es el de ElevenLabs; vacío = habla el propio celular.
     * Lleva la pregunta, la unidad y el tipo de atributo (marca, color…), nunca lo esperado.
     */
    public record Entrante(long id, String item, String municipio, String agente, String pregunta, String unidad,
                           String atributoTipo) {
    }

    /** Lo que dijo quien contestó. Con `cantidad`, se compara con la factura y manda sobre `respuesta`. */
    public record Reporte(String respuesta, Long cantidad, String atributo) {
    }
}
