package com.hackcroma.asistente.infrastructure.web;

import com.hackcroma.ai.infrastructure.deepinfra.DeepInfraProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Qué puede usar la página antes de mostrar el chat o el micrófono. Va fuera de `@AiModule` para
 * responder `ia: false` cuando el módulo está apagado, en vez de un 404. El agente de voz es uno propio
 * del asistente (`ASISTENTE_ELEVENLABS_AGENT_ID`), no el de la llamada al beneficiario: ese tiene otro
 * personaje y otras herramientas, y sin el nombre de la familia cierra la sesión. Si configuran el mismo, no se usa.
 * Sin agente propio, la web usa la voz del navegador o Whisper.
 */
@RestController
public class AsistenteConfigController {

    private final boolean ia;
    private final Voz voz;

    public AsistenteConfigController(ObjectProvider<DeepInfraProperties> props,
                                     @Value("${llamadas.elevenlabs:false}") boolean elevenlabs,
                                     @Value("${asistente.elevenlabs-agente:}") String agente,
                                     @Value("${llamadas.agente:}") String agenteDeLlamadas) {
        DeepInfraProperties p = props.getIfAvailable();
        this.ia = p != null && p.configured();
        boolean conAgente = elevenlabs && agente != null && !agente.isBlank()
                && !agente.strip().equals(agenteDeLlamadas == null ? "" : agenteDeLlamadas.strip());
        this.voz = new Voz(conAgente, conAgente ? agente.strip() : null);
    }

    @GetMapping("/asistente/config")
    public Config config() {
        return new Config(ia, voz);
    }

    public record Config(boolean ia, Voz voz) {
    }

    /** `agente` es el agent_id de ElevenLabs, o null si no hay. */
    public record Voz(boolean elevenlabs, String agente) {
    }
}
