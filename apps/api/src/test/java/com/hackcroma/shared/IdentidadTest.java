package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class IdentidadTest {

    private static MockHttpServletRequest con(String valor) {
        MockHttpServletRequest pedido = new MockHttpServletRequest();
        if (valor != null) {
            pedido.addHeader("Remote-User", valor);
        }
        return pedido;
    }

    @Test
    void tomaElCorreoEnMinusculas() {
        assertThat(Identidad.de(con(" Ana.Perez@Ejemplo.org "))).contains("ana.perez@ejemplo.org");
    }

    @Test
    void reconoceLaDemo() {
        assertThat(Identidad.de(con("demo"))).contains(Identidad.DEMO);
    }

    @Test
    void reconoceElBotDeTelegram() {
        assertThat(Identidad.de(con("telegram:123456789"))).contains("telegram:123456789");
        assertThat(Identidad.de(con(" Telegram:7 "))).contains("telegram:7");
        assertThat(Identidad.de(con("telegram:" + "1".repeat(20)))).isPresent();
        assertThat(Identidad.de(con("telegram:" + "1".repeat(21)))).isEmpty();
        assertThat(Identidad.de(con("telegram:"))).isEmpty();
        assertThat(Identidad.de(con("telegram:12a"))).isEmpty();
        assertThat(Identidad.de(con("telegram:-100123"))).isEmpty();
    }

    @Test
    void sinCabeceraNoHayIdentidad() {
        assertThat(Identidad.de(con(null))).isEmpty();
    }

    @Test
    void descartaLoQueNoEsUnCorreo() {
        assertThat(Identidad.de(con("raiz | rol coordinador"))).isEmpty();
        assertThat(Identidad.de(con("a@b.co\nquien x"))).isEmpty();
    }
}
