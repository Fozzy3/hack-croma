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
    void laAuditoriaLlevaUnaHuellaYNoElCorreo() {
        String ana = Identidad.huella("ana@ejemplo.org", "llave");
        assertThat(ana).matches("persona:[0-9a-f]{16}").isEqualTo(Identidad.huella("ana@ejemplo.org", "llave"));
        assertThat(ana).isNotEqualTo(Identidad.huella("luis@ejemplo.org", "llave")).isNotEqualTo(Identidad.huella("ana@ejemplo.org", "otra"));
        assertThat(Identidad.huella(Identidad.DEMO, "llave")).isEqualTo("demo");
    }

    @Test
    void losBloquesViejosSalenSinElCorreo() {
        assertThat(Identidad.tapar("pago | rol tesorero | quien ana@ejemplo.org | estado ab")).isEqualTo("pago | rol tesorero | quien [persona tapada] | estado ab");
        assertThat(Identidad.tapar("pago | quien telegram:123 | estado ab")).doesNotContain("123");
        for (String limpio : new String[] {"pago | quien demo | estado ab", "pago | quien persona:00ff | estado ab", "pago | rol tesorero | estado ab"}) {
            assertThat(Identidad.tapar(limpio)).isEqualTo(limpio);
        }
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
