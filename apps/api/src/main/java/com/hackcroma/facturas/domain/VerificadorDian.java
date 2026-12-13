package com.hackcroma.facturas.domain;

import java.util.Set;

/**
 * Estado de una factura electrónica ante la DIAN y sus eventos RADIAN. Con `CROMA_API_KEY` se consulta en vivo por
 * medio de Croma; sin ella, la demo la simula y con datos reales queda sin verificar.
 */
public interface VerificadorDian {

    /** `SIN_RESPUESTA`: no se pudo consultar. Nunca se aprueba por eso: la factura queda en revisión. */
    enum Estado { VALIDA, NO_EXISTE, ANULADA, SIN_RESPUESTA }

    /** RADIAN: reclamo de la factura. */
    String RECLAMO = "031";
    /** RADIAN: endoso en propiedad (factoring): el pago le corresponde a otro. */
    String ENDOSO = "037";

    /** `eventos`: códigos RADIAN de tres dígitos. `simulada`: la respuesta no viene de la DIAN. */
    record Consulta(Estado estado, Set<String> eventos, boolean simulada) {

        public static Consulta sinRespuesta() {
            return new Consulta(Estado.SIN_RESPUESTA, Set.of(), false);
        }

        public boolean endosada() {
            return eventos.contains(ENDOSO);
        }

        public boolean reclamada() {
            return eventos.contains(RECLAMO);
        }
    }

    /** `nit` es el del emisor (nueve dígitos, sin dígito de verificación). No lanza excepción: si falla, `SIN_RESPUESTA`. */
    Consulta consultar(String cufe, String nit);

    /** Si por esa empresa responde la simulación y no la DIAN. */
    default boolean simulada(String nit) {
        return true;
    }
}
