package com.hackcroma.asistente.infrastructure.web;

import com.hackcroma.ai.AiModule;
import com.hackcroma.ai.infrastructure.deepinfra.DeepInfraProperties;
import com.hackcroma.asistente.application.AsistenteService;
import com.hackcroma.asistente.domain.Canal;
import com.hackcroma.asistente.domain.Transcriptor;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Adaptador de entrada del asistente. Lo usan la web (chat y voz) y el bot de Telegram; el contrato
 * está en docs/asistente.md.
 *
 *   POST /asistente              pregunta y respuesta, con guardrail y datos de la emergencia
 *   POST /asistente/voz/texto    audio a texto con Whisper
 */
@RestController
@RequestMapping("/asistente")
@AiModule
public class AsistenteController {

    static final int PREGUNTA_MAXIMA = 4 * 1024;
    public static final int AUDIO_MAXIMO = 2 * 1024 * 1024;
    private static final List<String> AUDIOS = List.of("audio/webm", "audio/ogg", "audio/wav", "audio/mpeg");

    private final AsistenteService asistente;
    private final Transcriptor transcriptor;
    private final DeepInfraProperties props;

    public AsistenteController(AsistenteService asistente, Transcriptor transcriptor, DeepInfraProperties props) {
        this.asistente = asistente;
        this.transcriptor = transcriptor;
        this.props = props;
    }

    /** El rol del cuerpo manda; si falta, el de `X-Rol`, que la web manda en todas sus peticiones. */
    @PostMapping
    public AsistenteService.Respuesta preguntar(@RequestBody Pregunta body, HttpServletRequest pedido,
                                                @RequestHeader(value = "X-Rol", required = false) String rolCabecera) {
        if (pedido.getContentLengthLong() > PREGUNTA_MAXIMA) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "la pregunta pasa de 4 KB");
        }
        exigirKey();
        String rol = body.rol() != null && !body.rol().isBlank() ? body.rol()
                : rolCabecera != null && !rolCabecera.isBlank() ? rolCabecera.strip() : null;
        return asistente.responder(body.conversacion(), body.texto(), Canal.de(body.canal()), rol);
    }

    /** El cuerpo es el audio crudo; el tipo va en Content-Type (se aceptan parámetros como `;codecs=opus`). */
    @PostMapping("/voz/texto")
    public Map<String, String> transcribir(@RequestBody(required = false) byte[] audio,
                                           @RequestHeader(value = "Content-Type", required = false) String tipo) {
        String base = tipoBase(tipo);
        if (!AUDIOS.contains(base)) {
            throw new IllegalArgumentException("el audio debe ser audio/webm, audio/ogg, audio/wav o audio/mpeg");
        }
        if (audio == null || audio.length == 0) {
            throw new IllegalArgumentException("falta el audio");
        }
        if (audio.length > AUDIO_MAXIMO) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "el audio pasa de 2 MB");
        }
        exigirKey();
        return Map.of("texto", transcriptor.transcribir(audio, base));
    }

    private void exigirKey() {
        if (!props.configured()) {
            throw new IllegalStateException("el asistente no está disponible: falta DEEPINFRA_API_KEY");
        }
    }

    private static String tipoBase(String tipo) {
        if (tipo == null) {
            return "";
        }
        try {
            MediaType m = MediaType.parseMediaType(tipo);
            return m.getType() + "/" + m.getSubtype();
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /** `canal` es web, voz o telegram (null = web); `rol`, coordinador, ordenador, supervisor, tesorero o null. */
    public record Pregunta(UUID conversacion, String texto, String canal, String rol) {
    }
}
