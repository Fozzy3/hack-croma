package com.hackcroma.facturas;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.facturas.domain.VerificadorDian;
import com.hackcroma.facturas.infrastructure.dian.DianCroma;
import com.hackcroma.facturas.infrastructure.dian.DianSimulada;
import com.hackcroma.shared.croma.CromaCliente;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Siempre hay exactamente un verificador: Croma con clave, la simulación sin ella (o con la clave vacía). */
class VerificadorDianBeanTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            .withUserConfiguration(DianSimulada.class, DianCroma.class, CromaCliente.class);

    @Test
    void sinClaveOConClaveVaciaEsLaSimulada() {
        contexto.run(c -> assertThat(c).getBean(VerificadorDian.class).isInstanceOf(DianSimulada.class));
        contexto.withPropertyValues("croma.api-key=").run(c -> {
            assertThat(c).getBean(VerificadorDian.class).isInstanceOf(DianSimulada.class);
            assertThat(c).doesNotHaveBean(CromaCliente.class);
        });
    }

    @Test
    void conClaveEsCroma() {
        contexto.withPropertyValues("croma.api-key=croma_test_123").run(c ->
                assertThat(c).getBean(VerificadorDian.class).isInstanceOf(DianCroma.class));
    }
}
