package com.hackcroma.asistente.infrastructure.deepinfra;

import com.hackcroma.ai.AiModule;
import com.hackcroma.ai.infrastructure.deepinfra.DeepInfraProperties;
import com.hackcroma.asistente.domain.Transcriptor;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Whisper en DeepInfra, por la ruta compatible con OpenAI. Misma key que el chat. */
@Component
@AiModule
class WhisperDeepInfra implements Transcriptor {

    private static final Map<String, String> EXTENSION = Map.of(
            "audio/webm", "webm", "audio/ogg", "ogg", "audio/wav", "wav", "audio/mpeg", "mp3");

    private final RestClient cliente;
    private final DeepInfraProperties props;
    private final String modelo;

    WhisperDeepInfra(RestClient deepInfraRestClient, DeepInfraProperties props,
                     @Value("${asistente.modelo-stt:openai/whisper-large-v3-turbo}") String modelo) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.cliente = deepInfraRestClient.mutate().requestFactory(factory).build();
        this.props = props;
        this.modelo = modelo;
    }

    @Override
    public String transcribir(byte[] audio, String tipo) {
        if (!props.configured()) {
            throw new IllegalStateException("falta DEEPINFRA_API_KEY: sin ella no hay transcripción");
        }
        MultipartBodyBuilder partes = new MultipartBodyBuilder();
        partes.part("file", new ByteArrayResource(audio))
                .filename("audio." + EXTENSION.getOrDefault(tipo, "webm"))
                .contentType(MediaType.parseMediaType(tipo));
        partes.part("model", modelo);
        partes.part("language", "es");
        Transcripcion r;
        try {
            r = cliente.post().uri("/audio/transcriptions")
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(partes.build())
                    .retrieve()
                    .body(Transcripcion.class);
        } catch (RestClientException e) {
            throw new IllegalStateException("la transcripción no respondió; intenta de nuevo", e);
        }
        return r == null || r.text() == null ? "" : r.text().strip();
    }

    private record Transcripcion(String text) {
    }
}
