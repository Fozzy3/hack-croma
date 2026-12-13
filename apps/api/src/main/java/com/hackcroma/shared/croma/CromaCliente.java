package com.hackcroma.shared.croma;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/**
 * Cliente de Croma (https://docs.usecroma.com): POST con JSON y `Authorization: Bearer`. La clave vive solo en el
 * `.env` del back. Tiempos cortos: si Croma tarda, se sigue sin su respuesta y nada se aprueba por eso.
 */
@Component
@Conditional(ConCroma.class)
public class CromaCliente {

    static final Duration ESPERA = Duration.ofSeconds(5);

    private final RestClient cliente;

    @Autowired
    public CromaCliente(@Value("${croma.api-key}") String apiKey,
                        @Value("${croma.base-url:https://api.croma.run}") String baseUrl) {
        this(RestClient.builder().requestFactory(corta()), apiKey, baseUrl);
    }

    /** Las pruebas pasan un builder atado a MockRestServiceServer. */
    public CromaCliente(RestClient.Builder builder, String apiKey, String baseUrl) {
        this.cliente = builder
                .baseUrl(baseUrl == null || baseUrl.isBlank() ? "https://api.croma.run" : baseUrl.strip())
                .defaultHeader("Authorization", "Bearer " + apiKey.strip())
                // Las consultas en vivo son trabajos asíncronos: que espere poco y, si no alcanza, responde 202.
                .defaultHeader("Prefer", "wait=" + ESPERA.toSeconds())
                .build();
    }

    private static JdkClientHttpRequestFactory corta() {
        JdkClientHttpRequestFactory corta = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(ESPERA).build());
        corta.setReadTimeout(ESPERA.plusSeconds(1));
        return corta;
    }

    /** El `data` de la respuesta. Lanza excepción si Croma falla, no responde a tiempo o deja el trabajo pendiente (202). */
    public JsonNode consultar(String ruta, Map<String, ?> cuerpo) {
        var respuesta = cliente.post().uri(ruta).body(cuerpo).retrieve().toEntity(JsonNode.class);
        if (respuesta.getStatusCode().value() == 202) {
            throw new IllegalStateException("Croma no terminó a tiempo la consulta " + ruta);
        }
        JsonNode data = respuesta.getBody() == null ? null : respuesta.getBody().get("data");
        if (data == null || data.isNull()) {
            throw new IllegalStateException("Croma respondió sin datos a " + ruta);
        }
        return data;
    }
}
