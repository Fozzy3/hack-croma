package com.hackcroma.facturas.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import java.util.List;

/**
 * `estado` es registrada, bloqueada, rechazada o pagada. Una registrada se puede pagar
 * cuando `pendientes` está vacío. `recibida` es la cantidad ya confirmada.
 * `dian` es valida, no_existe o anulada; `dianSimulada`, si no respondió la DIAN de verdad; `secop`, sin_cobros, cobrada o sin_consultar. Null en las anteriores a V11.
 */
public record Factura(long id, long asignacionId, String numero, String cufe, LocalDate fecha, long cantidad,
                      long precioUnitario, long total, String estado, String regla, long faltante, long recibida,
                      List<Pendiente> pendientes, String dian, boolean dianSimulada, String secop) {

    /** Con esto empieza el motivo de un pendiente que frena: el responsable no basta, el supervisor también llama y recibe. */
    public static final String ALERTA = "Alerta: ";

    /** Rojo: bloqueada, rechazada o con una alerta abierta. Amarillo: falta el recibido, llamar a los beneficiarios o que contesten. Verde: lista para pagar o pagada. */
    @JsonProperty
    public String nivel() {
        if (estado.equals("bloqueada") || estado.equals("rechazada")
                || pendientes.stream().anyMatch(p -> p.motivo().startsWith(ALERTA))) {
            return "rojo";
        }
        return pendientes.isEmpty() ? "verde" : "amarillo";
    }

    /** Por qué está frenado el pago, quién lo resuelve y hace cuántos días. */
    public record Pendiente(String motivo, String responsable, int dias) {
    }
}
