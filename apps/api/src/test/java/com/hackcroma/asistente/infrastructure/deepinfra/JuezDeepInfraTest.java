package com.hackcroma.asistente.infrastructure.deepinfra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class JuezDeepInfraTest {

    @Test
    void leeLaPalabraDelJuez() {
        assertThat(JuezDeepInfra.leer(" dentro.").bloqueado()).isFalse();
        assertThat(JuezDeepInfra.leer("FUERA").motivo()).isEqualTo("fuera_de_alcance");
        assertThatThrownBy(() -> JuezDeepInfra.leer("No sé")).isInstanceOf(IllegalStateException.class);
    }
}
