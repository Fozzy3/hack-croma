package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.analisis.application.ContrafactualService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.Precalentado;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Las dos lecturas pesadas se hacen antes de que alguien abra la pantalla, y el documento en el objeto se tapa. */
class PrecalentadoTest {

    private static Precalentado con(AnalisisDb db) {
        AnalisisService analisis = new AnalisisService(db);
        return new Precalentado(db, analisis, new ContrafactualService(analisis, db));
    }

    @Test
    void dejaTodoEnCacheYCadaVueltaVuelveALeer() {
        AnalisisDb db = mock(AnalisisDb.class);
        when(db.configurada()).thenReturn(true);
        when(db.list(any(), any())).thenReturn(List.of());
        AnalisisService analisis = new AnalisisService(db);
        ContrafactualService contrafactual = new ContrafactualService(analisis, db);
        Precalentado p = new Precalentado(db, analisis, contrafactual);

        p.calentar();
        analisis.sismo(null, 50, 0);
        contrafactual.calcular(null);
        verify(db, times(1)).list(contains("v_contratos_sismo"), any());

        p.calentar();
        verify(db, times(2)).list(contains("v_contratos_sismo"), any());
    }

    @Test
    void sinBodegaNoConsultaYSiFallaNoRevienta() {
        AnalisisDb sin = mock(AnalisisDb.class);
        con(sin).calentar();
        verify(sin, never()).list(any(), any());

        AnalisisDb caida = mock(AnalisisDb.class);
        when(caida.configurada()).thenReturn(true);
        when(caida.list(any(), any())).thenThrow(new IllegalStateException("caída"));
        assertThatCode(() -> con(caida).calentar()).doesNotThrowAnyException();
    }

    @Test
    void elObjetoNoMuestraCedulas() {
        assertThat(AnalisisDb.taparDocumento("pago a ANA PÉREZ C.C. 1020304050 por arriendo"))
                .isEqualTo("pago a ANA PÉREZ C.C. [documento tapado] por arriendo");
        assertThat(AnalisisDb.taparDocumento("ANA CC: 1.020.304.050")).isEqualTo("ANA CC: [documento tapado]");
        assertThat(AnalisisDb.taparDocumento("cédula de ciudadanía No. 52.123.456")).doesNotContain("52.123.456");
        // Un valor en pesos y un contrato no son una cédula.
        assertThat(AnalisisDb.taparDocumento("aporte de la CCC $1.234.567.890")).contains("$1.234.567.890");
        assertThat(AnalisisDb.taparDocumento("contrato CO1.PCCNTR.6851520")).contains("6851520");
    }
}
