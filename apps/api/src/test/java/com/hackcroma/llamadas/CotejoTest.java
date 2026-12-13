package com.hackcroma.llamadas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.llamadas.domain.Cotejo;
import com.hackcroma.llamadas.domain.Cotejo.Esperado;
import com.hackcroma.llamadas.domain.Cotejo.Resultado;
import com.hackcroma.llamadas.domain.PesoRiesgo;
import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.TelefonoSeudonimo;
import org.junit.jupiter.api.Test;

/** Lo que dice la familia contra lo que dice la factura, el peso de riesgo y la huella del teléfono. */
class CotejoTest {

    private static final Esperado DIEZ = new Esperado(10, null, null);
    private static final Esperado CRISTAL = new Esperado(4, "marca", "Cristal");

    @Test
    void dentroDeLaToleranciaSeConfirma() {
        assertThat(Cotejo.comparar(DIEZ, 10, null, 10)).isEqualTo(new Resultado("confirmado", "si", 0));
        assertThat(Cotejo.comparar(DIEZ, 9, null, 10).veredicto()).isEqualTo("confirmado");
        assertThat(Cotejo.comparar(DIEZ, 12, null, 10).veredicto()).as("de más no frena").isEqualTo("confirmado");
        assertThat(Cotejo.comparar(DIEZ, 9, null, 0).veredicto()).as("sin tolerancia").isEqualTo("entrega_incompleta");
    }

    @Test
    void menosEsEntregaIncompletaConLaDiferenciaYCeroEsNoRecibio() {
        assertThat(Cotejo.comparar(DIEZ, 6, null, 10)).isEqualTo(new Resultado("entrega_incompleta", "incompleto", 4));
        assertThat(Cotejo.comparar(DIEZ, 0, null, 10)).isEqualTo(new Resultado("no_recibio", "no", 10));
        assertThatThrownBy(() -> Cotejo.comparar(DIEZ, -1, null, 10)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void elAtributoSeComparaSinTildesNiMayusculasYSoloSiLaFacturaLoTrae() {
        assertThat(Cotejo.comparar(CRISTAL, 4, "cristal", 10).veredicto()).isEqualTo("confirmado");
        assertThat(Cotejo.comparar(CRISTAL, 4, "agua Cristal", 10).veredicto()).isEqualTo("confirmado");
        assertThat(Cotejo.comparar(CRISTAL, 4, "Postobón", 10)).isEqualTo(new Resultado("atributo_distinto", "si", 0));
        assertThat(Cotejo.comparar(CRISTAL, 4, null, 10).veredicto()).as("no lo dijo: solo cantidad").isEqualTo("confirmado");
        assertThat(Cotejo.comparar(CRISTAL, 2, "Postobón", 10).veredicto()).as("primero la cantidad")
                .isEqualTo("entrega_incompleta");
        assertThat(Cotejo.comparar(DIEZ, 10, "lo que sea", 10).veredicto()).isEqualTo("confirmado");
        assertThat(new Esperado(3, "marca", " ").conAtributo()).isFalse();
    }

    @Test
    void elPesoSubeConLasSenalesYTieneTope() {
        Muestreo.Regla regla = new Muestreo.Regla(50_000_000, 10);
        assertThat(new PesoRiesgo(0, false, null, 100, 100L, 1_000).entrega(1, regla).peso()).isEqualTo(1);
        Muestreo.Entrega e = new PesoRiesgo(1, true, "amarillo", 110, 100L, 1_000).entrega(2, regla);
        assertThat(e.peso()).isEqualTo(5);   // 1 + alerta + reciente + amarillo + sobre referencia
        assertThat(e.riesgos()).hasSize(4);
        assertThat(new PesoRiesgo(5, true, "rojo", 200, 100L, 30_000_000).entrega(3, regla).peso())
                .isEqualTo(PesoRiesgo.MAXIMO);
        assertThat(new PesoRiesgo(0, false, "verde", 100, null, 25_000_000).entrega(4, regla).riesgos())
                .containsExactly("monto desde la mitad del umbral");
    }

    @Test
    void laHuellaDelTelefonoNoDependeDelFormatoNiRevelaElNumero() {
        TelefonoSeudonimo t = new TelefonoSeudonimo("llave");
        String h = t.huella("+57 300 123 4567");
        assertThat(h).matches("[0-9a-f]{64}").doesNotContain("3001234567");
        assertThat(t.huella("3001234567")).isEqualTo(h);
        assertThat(t.huella("573001234567")).isEqualTo(h);
        assertThat(t.huella("+573001234568")).isNotEqualTo(h);
        assertThat(new TelefonoSeudonimo("otra llave").huella("+573001234567")).as("sin la llave no se recalcula")
                .isNotEqualTo(h);
        // printf %s 573001234567 | openssl dgst -sha256 -hmac llave
        assertThat(h).isEqualTo("44d99996aad145c247f1bdcfd200116e007373e589dcf0a60f30caaa561a723b");
        assertThatThrownBy(() -> t.huella("12")).isInstanceOf(IllegalArgumentException.class);
    }
}
