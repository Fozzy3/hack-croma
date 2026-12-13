package com.hackcroma.veeduria;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.veeduria.domain.Saneador;
import com.hackcroma.veeduria.domain.TipoReporte;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

/** Clasificación por palabras clave y saneado del texto: sin red, sin IA y sin base. */
class TipoReporteTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "En mi vereda no llegó nada                         | no_llego",
            "NUNCA LLEGARON los mercados!!                      | no_llego",
            "acá no ha venido nadie con ayudas                  | no_llego",
            "nada                                               | no_llego",
            "Llegó incompleto, faltan 3 mercados                | incompleto",
            "solo llegaron la mitad de las tejas                | incompleto",
            "el mercado no llegó completo                       | incompleto",
            "las tejas llegaron rotas                           | mala_calidad",
            "el arroz estaba podrido y el agua vencida          | mala_calidad",
            "Nos cobraron 20 mil por el mercado                 | cobro_indebido",
            "me cobraron por el mercado que llegó incompleto    | cobro_indebido",
            "el presidente de la junta nos hizo pagar una cuota | cobro_indebido",
            "¿a qué hora abren el albergue?                     | otro",
    })
    void clasifica(String texto, String tipo) {
        assertThat(TipoReporte.clasificar(texto).codigo()).isEqualTo(tipo);
    }

    @Test
    void lasClavesEmpiezanEnUnaPalabra() {
        // «rota» no debe salir de «protesta», ni «falt» de «asfalto».
        assertThat(TipoReporte.clasificar("hubo una protesta en el asfalto")).isEqualTo(TipoReporte.OTRO);
    }

    @Test
    void elSaneadoQuitaDatosPersonalesYHtml() {
        String limpio = Saneador.limpiar("No llegó nada <script>alert(1)</script> llamen al 300 123 4567 o a juan@correo.com, cc 1.020.304.050\u0000");
        assertThat(limpio)
                .doesNotContain("<", ">", "300 123 4567", "juan@correo.com", "1.020.304.050", "\u0000")
                .contains("No llegó nada", Saneador.OCULTO);
        assertThat(Saneador.limpiar("x".repeat(900))).hasSize(Saneador.MAXIMO);
        // Lo corto y útil se queda: cantidades y horas no son datos personales.
        assertThat(Saneador.limpiar("faltan 3 mercados desde el 10 de agosto")).isEqualTo("faltan 3 mercados desde el 10 de agosto");
    }

    @Test
    void redondeaAUnKilometro() {
        assertThat(Saneador.redondear(4.81234)).isEqualTo(4.81);
        assertThat(Saneador.redondear(-75.69666)).isEqualTo(-75.70);
        assertThat(Saneador.redondear(null)).isNull();
    }
}
