package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ParecidoTest {

    @Test
    void elMismoItemEscritoDistinto() {
        assertThat(Parecido.items("Tanques de agua de 2.000 litros", "TANQUE AGUA 2000 LITROS")).isEqualTo(1);
        assertThat(Parecido.items("Carrotanques de agua", "carrotanque")).isGreaterThanOrEqualTo(0.5);
        assertThat(Parecido.items("Camión de volteo", "Camiones volteo")).isEqualTo(1);
    }

    @Test
    void otroTamanoUOtroItemNoSeParecen() {
        assertThat(Parecido.items("Tanque de 500 litros", "Tanque de 2000 litros")).isZero();
        assertThat(Parecido.items("Tanques de agua", "Filtros de agua familiares")).isLessThan(0.5);
        assertThat(Parecido.items("de", "")).isZero();
    }
}
