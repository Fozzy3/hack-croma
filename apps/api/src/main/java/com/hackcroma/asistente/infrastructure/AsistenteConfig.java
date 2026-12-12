package com.hackcroma.asistente.infrastructure;

import com.hackcroma.ai.AiModule;
import com.hackcroma.ai.domain.ChatModel;
import com.hackcroma.ai.domain.ConversationStore;
import com.hackcroma.asistente.application.AsistenteService;
import com.hackcroma.asistente.application.CadenaGuardia;
import com.hackcroma.asistente.domain.Contexto;
import com.hackcroma.asistente.domain.ReglasLocales;
import com.hackcroma.asistente.infrastructure.deepinfra.JuezDeepInfra;
import com.hackcroma.asistente.infrastructure.laya.LayaGuardia;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Arma el núcleo. El orden de la cadena va aquí, a la vista: reglas, Laya y el juez. */
@Configuration
@AiModule
class AsistenteConfig {

    @Bean
    CadenaGuardia cadenaGuardia(LayaGuardia laya, JuezDeepInfra juez) {
        return new CadenaGuardia(List.of(new ReglasLocales(), laya, juez));
    }

    @Bean
    AsistenteService asistenteService(ChatModel modelo, ConversationStore conversaciones, Contexto contexto,
                                      CadenaGuardia cadena, @Value("${asistente.historial:4}") int turnos) {
        return new AsistenteService(modelo, conversaciones, contexto, cadena, turnos);
    }
}
