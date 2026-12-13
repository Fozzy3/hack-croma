package com.hackcroma.llamadas.domain;

import com.hackcroma.shared.Parecido;

/**
 * La llamada no pregunta «¿recibió?», que se contesta con un sí: pregunta un hecho que se puede comparar
 * con la factura («¿cuántos llegaron?» y, si la línea lo tiene, un atributo que se ve: marca, color,
 * tamaño, presentación). Lo esperado nunca se le dice a quien contesta; aquí se compara después.
 *
 * <ul>
 *   <li>0 → no_recibio.</li>
 *   <li>Menos que lo esperado, fuera de la tolerancia → entrega_incompleta, con la diferencia.</li>
 *   <li>Cantidad bien pero otro atributo → atributo_distinto.</li>
 *   <li>Lo demás → confirmado. Si no dijo el atributo, se confirma solo la cantidad.</li>
 * </ul>
 */
public final class Cotejo {

    private Cotejo() {
    }

    /** `atributoTipo` (marca, color…) y `atributo` (el valor de la factura) van juntos o vacíos. */
    public record Esperado(long cantidad, String atributoTipo, String atributo) {
        public Esperado {
            if (cantidad <= 0) {
                throw new IllegalArgumentException("la cantidad esperada es mayor que cero");
            }
            if (atributo == null || atributo.isBlank() || atributoTipo == null || atributoTipo.isBlank()) {
                atributoTipo = null;
                atributo = null;
            }
        }

        public boolean conAtributo() {
            return atributo != null;
        }
    }

    /**
     * `veredicto`: confirmado, entrega_incompleta, atributo_distinto o no_recibio. `respuesta` es la que
     * queda en la llamada (si, incompleto o no). `faltan` es la diferencia en unidades (0 si no falta).
     */
    public record Resultado(String veredicto, String respuesta, long faltan) {
    }

    /** `tolerancia` en porcentaje: con 10, de 10 esperadas pasan 9. */
    public static Resultado comparar(Esperado esperado, long cantidad, String atributo, int tolerancia) {
        if (cantidad < 0) {
            throw new IllegalArgumentException("la cantidad reportada no puede ser negativa");
        }
        if (tolerancia < 0 || tolerancia > 100) {
            throw new IllegalArgumentException("la tolerancia va de 0 a 100");
        }
        if (cantidad == 0) {
            return new Resultado("no_recibio", "no", esperado.cantidad());
        }
        if (cantidad * 100 < esperado.cantidad() * (100L - tolerancia)) {
            return new Resultado("entrega_incompleta", "incompleto", esperado.cantidad() - cantidad);
        }
        if (esperado.conAtributo() && atributo != null && !atributo.isBlank() && !coincide(esperado.atributo(), atributo)) {
            return new Resultado("atributo_distinto", "si", 0);
        }
        return new Resultado("confirmado", "si", 0);
    }

    /** «Postobón» y «postobon», o «bolsa de 6 litros» y «bolsas 6 litros», son lo mismo. */
    static boolean coincide(String esperado, String dicho) {
        String a = Parecido.limpiar(esperado);
        String b = Parecido.limpiar(dicho);
        return !a.isEmpty() && !b.isEmpty() && (a.contains(b) || b.contains(a) || Parecido.items(a, b) >= 0.5);
    }
}
