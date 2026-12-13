package com.hackcroma.llamadas.infrastructure.elevenlabs;

import com.hackcroma.llamadas.domain.Telefonia;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Llamada saliente con ElevenLabs Agents y su integración con Twilio: el número de Twilio se importa
 * en ElevenLabs y queda un `phone_number_id`. Apagada por defecto (`LLAMADAS_REALES=false`).
 *
 * <ul>
 *   <li>Marcar: {@code POST /v1/convai/twilio/outbound-call} con agent_id, agent_phone_number_id y to_number.</li>
 *   <li>Resultado: {@code GET /v1/convai/conversations/{id}} o el webhook post-llamada, firmado con HMAC.</li>
 * </ul>
 *
 * La respuesta sale del dato que recoge el agente (pestaña Analysis → Data collection, campo `respuesta`):
 * si falta o no es una de las cuatro, queda sin_confirmar y decide el revisor leyendo la transcripción.
 * No la deducimos del texto: un «sí» puede ser «sí, soy yo» o «sí, confirmo que no recibí».
 */
@Component
public class ElevenLabsTelefonia implements Telefonia {

    static final String DATO = "respuesta";
    /** Lo que la persona dice que llegó: se compara con la factura, que el agente no conoce. */
    static final String CANTIDAD = "cantidad";
    static final String ATRIBUTO = "atributo";
    private static final Set<String> RESPUESTAS = Set.of("si", "no", "incompleto", "no_sabe");
    /** La misma tolerancia que el SDK oficial para avisos viejos. */
    private static final Duration TOLERANCIA = Duration.ofMinutes(30);

    private final boolean activa;
    private final String agente;
    private final String numero;
    private final byte[] secreto;
    private final RestClient cliente;
    private final Clock reloj;
    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    public ElevenLabsTelefonia(@Value("${llamadas.reales.activas:false}") boolean activas,
                               @Value("${llamadas.reales.api-key:}") String apiKey,
                               @Value("${llamadas.reales.agente:}") String agente,
                               @Value("${llamadas.reales.numero:}") String numero,
                               @Value("${llamadas.reales.secreto-webhook:}") String secreto,
                               @Value("${llamadas.reales.url:https://api.elevenlabs.io}") String url) {
        this(activas, apiKey, agente, numero, secreto, conPlazo(RestClient.builder().baseUrl(url)), Clock.systemUTC());
    }

    ElevenLabsTelefonia(boolean activas, String apiKey, String agente, String numero, String secreto,
                        RestClient.Builder builder, Clock reloj) {
        this.agente = limpio(agente);
        this.numero = limpio(numero);
        this.activa = activas && !limpio(apiKey).isEmpty() && !this.agente.isEmpty() && !this.numero.isEmpty();
        this.secreto = limpio(secreto).getBytes(StandardCharsets.UTF_8);
        this.cliente = builder.defaultHeader("xi-api-key", limpio(apiKey)).build();
        this.reloj = reloj;
    }

    private static RestClient.Builder conPlazo(RestClient.Builder builder) {
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory();
        fabrica.setReadTimeout(Duration.ofSeconds(15));
        return builder.requestFactory(fabrica);
    }

    private static String limpio(String valor) {
        return valor == null ? "" : valor.strip();
    }

    @Override
    public boolean activa() {
        return activa;
    }

    @Override
    public Inicio llamar(String destino, Map<String, String> variables) {
        if (!activa) {
            throw new IllegalStateException("llamadas reales apagadas: faltan LLAMADAS_REALES=true, ELEVENLABS_API_KEY, "
                    + "ELEVENLABS_PHONE_NUMBER_ID o el agente");
        }
        JsonNode r = json.readTree(cliente.post().uri("/v1/convai/twilio/outbound-call")
                .body(Map.of("agent_id", agente, "agent_phone_number_id", numero, "to_number", destino,
                        "conversation_initiation_client_data", Map.of("dynamic_variables", variables)))
                .retrieve().body(String.class));
        String conversacion = r.path("conversation_id").asString("");
        if (!r.path("success").asBoolean(false) || conversacion.isEmpty()) {
            throw new IllegalStateException("ElevenLabs no pudo marcar: " + r.path("message").asString("sin detalle"));
        }
        return new Inicio(conversacion, r.path("callSid").asString(""));
    }

    @Override
    public Resultado consultar(String conversacion) {
        if (!activa) {
            throw new IllegalStateException("llamadas reales apagadas");
        }
        return leer(json.readTree(cliente.get().uri("/v1/convai/conversations/{id}", conversacion)
                .retrieve().body(String.class)));
    }

    /** El cuerpo de GET conversación y el `data` del webhook traen la misma forma. */
    Resultado leer(JsonNode c) {
        String estado = switch (c.path("status").asString("")) {
            case "done" -> "terminada";
            case "failed" -> "fallida";
            default -> "en_curso";
        };
        if (estado.equals("en_curso")) {
            return Resultado.enCurso();
        }
        StringBuilder texto = new StringBuilder();
        for (JsonNode turno : c.path("transcript")) {
            String mensaje = turno.path("message").asString("");
            if (!mensaje.isBlank()) {
                texto.append(turno.path("role").asString("").equals("agent") ? "agente" : "beneficiario")
                        .append(": ").append(mensaje.strip()).append('\n');
            }
        }
        JsonNode datos = c.path("analysis").path("data_collection_results");
        String valor = normalizar(datos.path(DATO).path("value").asString(""));
        boolean clara = RESPUESTAS.contains(valor);
        Long cantidad = cantidad(datos.path(CANTIDAD).path("value"));
        String atributo = datos.path(ATRIBUTO).path("value").asString("").strip();
        JsonNode meta = c.path("metadata");
        return new Resultado(estado, clara ? valor : "sin_confirmar", clara || cantidad != null ? "analisis" : "sin_dato",
                texto.toString(),
                meta.path("start_time_unix_secs").isNumber() ? meta.path("start_time_unix_secs").asLong() : null,
                meta.path("call_duration_secs").isNumber() ? meta.path("call_duration_secs").asInt() : null,
                cantidad, atributo.isEmpty() || atributo.length() > 200 ? null : atributo);
    }

    /** Número entero no negativo, o texto con solo dígitos («3», «3.0»). Lo demás («tres», vacío) = no lo dijo. */
    static Long cantidad(JsonNode v) {
        if (v.isNumber()) {
            double d = v.asDouble();
            return d >= 0 && d == Math.floor(d) && d < 1e12 ? (long) d : null;
        }
        String texto = v.asString("").strip().replaceFirst("\\.0+$", "");
        return texto.matches("[0-9]{1,12}") ? Long.parseLong(texto) : null;
    }

    /** «Sí», «SI », «no sabe» y «no_sabe» cuentan igual. */
    static String normalizar(String valor) {
        String sinTildes = Normalizer.normalize(valor, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinTildes.strip().toLowerCase(Locale.ROOT).replaceAll("[\\s-]+", "_");
    }

    /**
     * Encabezado `ElevenLabs-Signature: t=<unix>,v0=<hex>`, con hex = HMAC-SHA256(secreto, "<t>.<cuerpo>").
     * Sin secreto configurado no se acepta ningún aviso: queda la consulta.
     */
    @Override
    public Optional<Aviso> aviso(String cuerpo, String firma) {
        if (secreto.length == 0 || firma == null || cuerpo == null) {
            return Optional.empty();
        }
        String t = null;
        String v0 = null;
        for (String parte : firma.split(",")) {
            String p = parte.strip();
            if (p.startsWith("t=")) {
                t = p.substring(2);
            } else if (p.startsWith("v0=")) {
                v0 = p.substring(3);
            }
        }
        if (t == null || v0 == null || !t.matches("[0-9]{1,12}")
                || Long.parseLong(t) < reloj.instant().minus(TOLERANCIA).getEpochSecond()) {
            return Optional.empty();
        }
        if (!MessageDigest.isEqual(hmac(t + "." + cuerpo).getBytes(StandardCharsets.UTF_8),
                v0.getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        JsonNode evento = json.readTree(cuerpo);
        JsonNode data = evento.path("data");
        String conversacion = data.path("conversation_id").asString("");
        return Optional.of(new Aviso(conversacion, switch (evento.path("type").asString("")) {
            case "post_call_transcription" -> leer(data);
            case "call_initiation_failure" -> new Resultado("fallida", "sin_confirmar", "sin_dato", "", null, 0);
            default -> null;   // el audio y lo demás no cambian nada
        }));
    }

    String hmac(String mensaje) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secreto, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(mensaje.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
