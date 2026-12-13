package com.hackcroma.ai.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.ai.domain.ChatMessage;
import com.hackcroma.ai.domain.ChatModel;
import com.hackcroma.alertas.domain.Alerta;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class ExplicadorAlertasTest {

    @Test
    void mandaElTipoYLaEvidenciaPeroNoDeQuienEsLaAlerta() {
        ChatModel modelo = new ChatModel() {
            @Override
            public String complete(List<ChatMessage> messages) {
                return " " + messages.getLast().content() + " ";
            }

            @Override
            public void stream(List<ChatMessage> messages, Consumer<String> onToken) {
                throw new UnsupportedOperationException();
            }
        };
        Alerta alerta = new Alerta(1, "sobreprecio", null, 7L, null, "Agua, Marta Ejemplo", "30 % sobre la referencia.",
                "abierta", null, null, null, null);

        assertThat(new ExplicadorAlertas(modelo).explicar(alerta))
                .isEqualTo("Tipo: sobreprecio\nEvidencia: 30 % sobre la referencia.");
    }
}
