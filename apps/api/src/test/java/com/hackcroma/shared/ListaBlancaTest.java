package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Lo que se pega a una sentencia SQL como nombre solo puede ser uno de los permitidos. */
class ListaBlancaTest {

    @Test
    void deja_pasar_un_nombre_permitido() {
        assertThat(ListaBlanca.de("factura", "proveedor", "asignacion", "factura")).isEqualTo("factura");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "Factura", "factura ", "factura; DROP TABLE alerta", "factura_id = 1 OR 1=1 --",
            "alerta", "public.factura", "factura\u0000"})
    void rechaza_cualquier_otra_cosa(String valor) {
        assertThatThrownBy(() -> ListaBlanca.de(valor, "proveedor", "asignacion", "factura"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rechaza_nulo() {
        assertThatThrownBy(() -> ListaBlanca.de(null, "actor", "rubro")).isInstanceOf(IllegalArgumentException.class);
    }
}
