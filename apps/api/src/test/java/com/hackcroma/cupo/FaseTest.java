package com.hackcroma.cupo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.cupo.domain.Fase;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Los bordes de cada fase de la urgencia y cómo se endurecen las reglas. Sin base de datos. */
class FaseTest {

    private static final LocalDate SISMO = LocalDate.of(2026, 8, 10);
    private static final long M = 1_000_000;
    private static final Fase.Umbrales U = Fase.Umbrales.porDefecto();
    private static final String REFORZADA = "x".repeat(150);

    @ParameterizedTest
    @CsvSource({
            "-5, 0", "0, 0", "1, 1", "15, 1", "16, 2", "90, 2", "91, 3", "365, 3", "366, 0", "500, 0",
    })
    void cadaDiaCaeEnSuFase(int dia, int fase) {
        Fase f = Fase.de(SISMO, SISMO.plusDays(dia - 1L), U);
        assertThat(f.dia()).isEqualTo(dia);
        assertThat(f.numero()).isEqualTo(fase);
        assertThat(f.vigente()).isEqualTo(fase > 0);
    }

    @Test
    void elDiaUnoEsElDeLaDeclaratoriaYLaVigenciaVenceEnAgostoDe2027() {
        assertThat(Fase.de(SISMO, SISMO, U).dia()).isEqualTo(1);
        assertThat(Fase.de(SISMO, LocalDate.of(2026, 8, 12), U).numero()).as("día 3").isEqualTo(1);
        assertThat(Fase.de(SISMO, LocalDate.of(2027, 4, 10), U).numero()).as("mes 8").isEqualTo(3);
        assertThat(Fase.de(SISMO, SISMO, U).hasta()).isEqualTo(LocalDate.of(2026, 8, 24));
        assertThat(Fase.de(SISMO, LocalDate.of(2027, 4, 10), U).hasta()).isEqualTo(LocalDate.of(2027, 8, 9));
    }

    @Test
    void elTopeDeUnaAsignacionDirectaSeEncogePorFase() {
        assertThat(Fase.de(SISMO, SISMO.plusDays(2), U).topeDirecto()).isEqualTo(1_500 * M);
        assertThat(Fase.de(SISMO, SISMO.plusDays(30), U).topeDirecto()).isEqualTo(750 * M);
        assertThat(Fase.de(SISMO, SISMO.plusDays(200), U).topeDirecto()).isEqualTo(300 * M);
        assertThat(Fase.de(SISMO, SISMO.plusDays(400), U).topeDirecto()).isZero();
    }

    @Test
    void elMismoContratoPasaElDia3YSeFrenaElMes8() {
        Fase dia3 = Fase.de(SISMO, LocalDate.of(2026, 8, 12), U);
        Fase mes8 = Fase.de(SISMO, LocalDate.of(2027, 4, 10), U);

        assertThat(dia3.evaluar(400 * M, null)).isEqualTo(new Fase.Evaluacion(null, 0, null));
        assertThat(mes8.evaluar(400 * M, REFORZADA)).isEqualTo(new Fase.Evaluacion("U2", 100 * M, null));
        assertThat(mes8.evaluar(200 * M, null).regla()).isEqualTo("U3");
        assertThat(mes8.evaluar(200 * M, "  ").regla()).isEqualTo("U3");
        Fase.Evaluacion corta = mes8.evaluar(200 * M, "Agua para albergues");
        assertThat(corta.regla()).isNull();
        assertThat(corta.revision()).contains("U4", "Ley 1523 de 2012");
        assertThat(mes8.evaluar(200 * M, REFORZADA)).isEqualTo(new Fase.Evaluacion(null, 0, null));
    }

    @Test
    void enLaFase2BastaUnaJustificacionCorta() {
        Fase f = Fase.de(SISMO, SISMO.plusDays(40), U);
        assertThat(f.evaluar(100 * M, null).regla()).isEqualTo("U3");
        assertThat(f.evaluar(100 * M, "Agua para albergues")).isEqualTo(new Fase.Evaluacion(null, 0, null));
        assertThat(f.evaluar(751 * M, "Agua para albergues")).isEqualTo(new Fase.Evaluacion("U2", M, null));
    }

    @Test
    void despuesDeUnAnoNoHayContratacionDirecta() {
        Fase vencida = Fase.de(SISMO, SISMO.plusDays(365), U);
        assertThat(vencida.evaluar(1, REFORZADA).regla()).isEqualTo("U1");
        assertThat(Fase.mensaje("U1")).contains("Ley 1523 de 2012, art. 66");
        assertThat(Fase.de(SISMO, SISMO.minusDays(1), U).evaluar(1, REFORZADA).regla()).isEqualTo("U1");
    }

    @Test
    void losUmbralesSeConfiguranYSeValidan() {
        var corta = new Fase.Umbrales(5, 10, 20, 100, 40, 10, 100 * M, 30);
        assertThat(Fase.de(SISMO, SISMO.plusDays(5), corta).numero()).isEqualTo(2);
        assertThat(Fase.de(SISMO, SISMO.plusDays(5), corta).topeDirecto()).isEqualTo(40 * M);
        assertThat(Fase.de(SISMO, SISMO.plusDays(20), corta).vigente()).isFalse();
        assertThatThrownBy(() -> new Fase.Umbrales(15, 10, 365, 100, 50, 20, M, 150)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Fase.Umbrales(15, 90, 365, 100, 50, 20, 0, 150)).isInstanceOf(IllegalArgumentException.class);
    }
}
