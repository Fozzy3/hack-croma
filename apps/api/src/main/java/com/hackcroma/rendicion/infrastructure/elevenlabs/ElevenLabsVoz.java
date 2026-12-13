package com.hackcroma.rendicion.infrastructure.elevenlabs;

import com.hackcroma.rendicion.domain.Voz;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Texto a voz de ElevenLabs: {@code POST /v1/text-to-speech/{voice_id}?output_format=mp3_44100_128} con
 * {@code xi-api-key}. Activa solo con {@code RENDICION_ELEVENLABS=true} (por defecto, lo que diga
 * {@code LLAMADAS_ELEVENLABS}), {@code ELEVENLABS_API_KEY} y {@code RENDICION_ELEVENLABS_VOZ}. Si falla, la
 * rendición sale igual, sin audio: la web la lee con la voz del navegador.
 *
 * <p>Lo único que sale es el guion ya verificado: cifras agregadas del municipio, sin datos personales.
 */
@Component
public class ElevenLabsVoz implements Voz {

    private static final Logger log = LoggerFactory.getLogger(ElevenLabsVoz.class);

    private final boolean activa;
    private final String voz;
    private final String modelo;
    private final RestClient cliente;

    @Autowired
    public ElevenLabsVoz(@Value("${rendicion.elevenlabs.activa:false}") boolean activa,
                         @Value("${rendicion.elevenlabs.api-key:}") String apiKey,
                         @Value("${rendicion.elevenlabs.voz:}") String voz,
                         @Value("${rendicion.elevenlabs.modelo:eleven_multilingual_v2}") String modelo,
                         @Value("${rendicion.elevenlabs.url:https://api.elevenlabs.io}") String url) {
        this(activa, apiKey, voz, modelo, conPlazo(RestClient.builder().baseUrl(url)));
    }

    ElevenLabsVoz(boolean activa, String apiKey, String voz, String modelo, RestClient.Builder builder) {
        this.voz = limpio(voz);
        this.modelo = limpio(modelo).isEmpty() ? "eleven_multilingual_v2" : limpio(modelo);
        this.activa = activa && !limpio(apiKey).isEmpty() && !this.voz.isEmpty();
        this.cliente = builder.defaultHeader("xi-api-key", limpio(apiKey)).build();
    }

    private static RestClient.Builder conPlazo(RestClient.Builder builder) {
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory();
        fabrica.setReadTimeout(Duration.ofSeconds(30));
        return builder.requestFactory(fabrica);
    }

    @Override
    public boolean activa() {
        return activa;
    }

    @Override
    public Optional<byte[]> sintetizar(String texto) {
        if (!activa || texto == null || texto.isBlank()) {
            return Optional.empty();
        }
        try {
            byte[] mp3 = cliente.post()
                    .uri(u -> u.path("/v1/text-to-speech/{voz}").queryParam("output_format", "mp3_44100_128").build(voz))
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.valueOf("audio/mpeg"))
                    .body(Map.of("text", texto, "model_id", modelo))
                    .retrieve()
                    .body(byte[].class);
            return mp3 == null || mp3.length == 0 ? Optional.empty() : Optional.of(mp3);
        } catch (RestClientException e) {
            log.warn("rendicion sin audio de ElevenLabs fallo={}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private static String limpio(String s) {
        return s == null ? "" : s.strip();
    }
}
