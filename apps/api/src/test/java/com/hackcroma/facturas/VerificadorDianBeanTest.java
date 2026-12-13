package com.hackcroma.facturas;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.facturas.domain.VerificadorDian;
import com.hackcroma.facturas.infrastructure.dian.DianCroma;
import com.hackcroma.facturas.infrastructure.dian.DianSimulada;
import com.hackcroma.shared.croma.CromaCliente;
import com.hackcroma.shared.modo.ModoDatos;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Siempre hay exactamente un verificador: Croma con clave, la simulación sin ella (o con la clave vacía). */
class VerificadorDianBeanTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(DianSimulada.class, DianCroma.class, CromaCliente.class, ModoDatos.class);

    @Test
    void sinClaveOConClaveVaciaEsLaSimulada() {
        contexto.run(c -> assertThat(c).getBean(VerificadorDian.class).isInstanceOf(DianSimulada.class));
        contexto.withPropertyValues("croma.api-key=").run(c -> {
            assertThat(c).getBean(VerificadorDian.class).isInstanceOf(DianSimulada.class);
            assertThat(c).doesNotHaveBean(CromaCliente.class);
        });
    }

    @Test
    void conDatosRealesNadaSeApruebaPorDefecto() {
        for (String clave : new String[] {"", "croma_test_123"}) {
            contexto.withPropertyValues("kupo.modo-datos=real", "croma.api-key=" + clave).run(c -> {
                VerificadorDian dian = c.getBean(VerificadorDian.class);
                // Un NIT de persona no se manda a Croma (legal.md): tampoco se puede dar por válido.
                assertThat(dian.consultar("a".repeat(96), "123456789").estado()).isEqualTo(VerificadorDian.Estado.SIN_RESPUESTA);
                assertThat(dian.simulada("123456789")).isFalse();
            });
        }
    }

    @Test
    void conClaveEsCroma() {
        contexto.withPropertyValues("croma.api-key=croma_test_123").run(c ->
                assertThat(c).getBean(VerificadorDian.class).isInstanceOf(DianCroma.class));
    }
}
