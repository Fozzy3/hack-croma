package com.hackcroma.shared.vivo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AreasTest {

    @Test
    void reconoceElAreaPorElSello() {
        assertThat(Areas.de("asignación #4 bloqueada | actor #1")).isEqualTo("cupo");
        assertThat(Areas.de("compromiso #2 verificado | total 1 -> 2")).isEqualTo("cupo");
        assertThat(Areas.de("factura #9 pagada | asignación #4")).isEqualTo("facturas");
        assertThat(Areas.de("recibido #1 | factura #9")).isEqualTo("facturas");
        assertThat(Areas.de("alerta #3 abierta | P1 | proveedor #2")).isEqualTo("alertas");
        assertThat(Areas.de("proveedor #2 inscrito | NIT 9")).isEqualTo("proveedores");
        assertThat(Areas.de("reputación proveedor #2 | evento #1")).isEqualTo("proveedores");
        assertThat(Areas.de("sorteo #1 revelado")).isEqualTo("llamadas");
        assertThat(Areas.de("lote de entregas #1 | actor #1")).isEqualTo("beneficiarios");
        assertThat(Areas.de("veeduria reporte #1 | alerta ciudadana #2 no_llego")).isEqualTo("veeduria");
        assertThat(Areas.de("algo nuevo")).isEqualTo("cadena");
    }

    @Test
    void elIdEsElPrimerNumero() {
        assertThat(Areas.id("factura #9 pagada | asignación #4")).isEqualTo(9L);
        assertThat(Areas.id("puntos movidos | motivo: x")).isNull();
    }
}
