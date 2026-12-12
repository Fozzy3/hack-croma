package com.hackcroma.facturas;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.Factura.Pendiente;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class NivelTest {

    private static final Pendiente ALERTA = new Pendiente("Alerta: posible duplicada", "revisor", 0);
    private static final Pendiente RECIBIDO = new Pendiente("Falta el recibido de 1 de 1", "un rol distinto de actor", 0);

    private static String nivel(String estado, Pendiente... pendientes) {
        return new Factura(1, 1, "F-1", "cufe", LocalDate.of(2026, 3, 1), 1, 1, 1, estado, null, 0, 0, List.of(pendientes), null, null).nivel();
    }

    @Test
    void rojoSiEstaFrenadaPorUnaReglaOUnaAlerta() {
        assertThat(nivel("bloqueada")).isEqualTo("rojo");
        assertThat(nivel("rechazada")).isEqualTo("rojo");
        assertThat(nivel("registrada", ALERTA, RECIBIDO)).isEqualTo("rojo");
    }

    @Test
    void amarilloSiSoloFaltaElRecibidoYVerdeSiNoFaltaNada() {
        assertThat(nivel("registrada", RECIBIDO)).isEqualTo("amarillo");
        assertThat(nivel("registrada")).isEqualTo("verde");
        assertThat(nivel("pagada")).isEqualTo("verde");
    }
}
