package com.hackcroma.cupo;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.cupo.domain.MetricaReto;
import org.junit.jupiter.api.Test;

class MetricaRetoTest extends BaseDePrueba {

    @Test
    void sinFacturasNoHayPorcentaje() {
        MetricaReto m = cupo.metricaReto();
        assertThat(m.facturado()).isZero();
        assertThat(m.porcentaje()).isNull();
        assertThat(m.calculadoEn()).isNotNull();
    }
}
