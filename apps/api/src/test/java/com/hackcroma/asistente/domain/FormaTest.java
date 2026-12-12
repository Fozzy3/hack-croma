package com.hackcroma.asistente.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FormaTest {

    @Test
    void vozQuedaEnTresFrasesSinListasNiSimbolos() {
        String modelo = """
                **Resumen del cupo:**
                - Agua tiene $20.000.000 disponibles.
                - Albergue tiene 30% asignado
                1. Hay dos alertas abiertas.
                Y una cuarta frase que sobra.""";

        String voz = Forma.ajustar(Canal.VOZ, modelo);

        assertThat(voz).doesNotContain("*", "-", "$", "%", "\n", "1.");
        assertThat(voz).contains("20.000.000 pesos", "30 por ciento");
        assertThat(voz.split("(?<=[.!?])\\s+")).hasSizeLessThanOrEqualTo(Forma.FRASES_VOZ);
        assertThat(voz).doesNotContain("sobra");
    }

    @Test
    void vozNoPartePorLosPuntosDeLasCifras() {
        assertThat(Forma.ajustar(Canal.VOZ, "A Agua le quedan $20.000.000. Es poco. Pide más. Otra. Otra más."))
                .isEqualTo("A Agua le quedan 20.000.000 pesos. Es poco. Pide más.");
    }

    @Test
    void telegramQuitaElMarkdownYLaWebLoDeja() {
        String texto = "## Cupo\n**Agua**: $ 20\n* uno";
        assertThat(Forma.ajustar(Canal.TELEGRAM, texto)).isEqualTo("Cupo\nAgua: $ 20\n- uno");
        assertThat(Forma.ajustar(Canal.WEB, texto)).isEqualTo(texto);
    }

    @Test
    void elCanalPorDefectoEsLaWeb() {
        assertThat(Canal.de(null)).isEqualTo(Canal.WEB);
        assertThat(Canal.de(" Voz ")).isEqualTo(Canal.VOZ);
    }
}
