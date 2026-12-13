package com.hackcroma.llamadas.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuánto más probable es que le toque la llamada a una entrega, según el proveedor y el contrato. Se calcula
 * al comprometer el sorteo, con los datos de ese momento, y el peso queda sellado (huella de `id:peso`).
 *
 * <pre>
 *   peso = 1
 *        + alertas abiertas del proveedor (hasta 2)
 *        + 1 si la empresa tiene menos de seis meses
 *        + 1 si las cotizaciones salieron en amarillo, 2 si en rojo
 *        + 1 si el precio pasa la referencia, 2 si la pasa en más de 30 %
 *        + 1 si el total llega a la mitad del monto que siempre se llama
 *   sin pasar de {@link #MAXIMO}
 * </pre>
 *
 * Una señal no es un fraude: solo sube la probabilidad de verificar. Con peso 1 la regla es la de siempre.
 */
public record PesoRiesgo(int alertasProveedor, boolean empresaReciente, String colusion, long precioUnitario,
                         Long precioReferencia, long total) {

    public static final int MAXIMO = 6;
    public static final String MONTO = "monto desde la mitad del umbral";

    public Muestreo.Entrega entrega(long id, Muestreo.Regla regla) {
        List<String> riesgos = new ArrayList<>();
        int peso = 1;
        if (alertasProveedor > 0) {
            peso += Math.min(alertasProveedor, 2);
            riesgos.add("%d alerta(s) abierta(s) del proveedor".formatted(alertasProveedor));
        }
        if (empresaReciente) {
            peso += 1;
            riesgos.add("empresa con menos de seis meses");
        }
        if ("amarillo".equals(colusion) || "rojo".equals(colusion)) {
            peso += colusion.equals("rojo") ? 2 : 1;
            riesgos.add("cotizaciones en " + colusion);
        }
        if (precioReferencia != null && precioReferencia > 0 && precioUnitario > precioReferencia) {
            boolean alto = precioUnitario * 100 > precioReferencia * 130;
            peso += alto ? 2 : 1;
            riesgos.add(alto ? "precio más de 30 % sobre la referencia" : "precio sobre la referencia");
        }
        if (total * 2 >= regla.montoSiempre()) {
            peso += 1;
            riesgos.add(MONTO);
        }
        return new Muestreo.Entrega(id, total, Math.min(peso, MAXIMO), riesgos);
    }
}
