package com.hackcroma.llamadas.infrastructure.elevenlabs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.hackcroma.llamadas.domain.Telefonia;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** El adaptador contra un HTTP falso: nunca marca de verdad. */
class ElevenLabsTelefoniaTest {

    private static final Instant AHORA = Instant.parse("2026-12-12T15:00:00Z");
    private static final String URL = "https://api.elevenlabs.io";

    private MockRestServiceServer servidor;
    private ElevenLabsTelefonia telefonia;

    @BeforeEach
    void preparar() {
        RestClient.Builder builder = RestClient.builder().baseUrl(URL);
        servidor = MockRestServiceServer.bindTo(builder).build();
        telefonia = new ElevenLabsTelefonia(true, "llave", "agente_1", "numero_1", "secreto", builder,
                Clock.fixed(AHORA, ZoneOffset.UTC));
    }

    @Test
    void marcaConElAgenteYElNumeroImportado() {
        servidor.expect(requestTo(URL + "/v1/convai/twilio/outbound-call")).andExpect(method(HttpMethod.POST))
                .andExpect(header("xi-api-key", "llave"))
                .andExpect(jsonPath("$.agent_id").value("agente_1"))
                .andExpect(jsonPath("$.agent_phone_number_id").value("numero_1"))
                .andExpect(jsonPath("$.to_number").value("+573001234567"))
                .andExpect(jsonPath("$.conversation_initiation_client_data.dynamic_variables.item").value("Agua"))
                .andRespond(withSuccess("""
                        {"success": true, "message": "ok", "conversation_id": "conv_1", "callSid": "CA1"}""",
                        MediaType.APPLICATION_JSON));
        assertThat(telefonia.llamar("+573001234567", Map.of("item", "Agua")))
                .isEqualTo(new Telefonia.Inicio("conv_1", "CA1"));
        servidor.verify();
    }

    @Test
    void siNoMarcaLoDice() {
        servidor.expect(requestTo(URL + "/v1/convai/twilio/outbound-call")).andRespond(withSuccess("""
                {"success": false, "message": "número no verificado", "conversation_id": null, "callSid": null}""",
                MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> telefonia.llamar("+573001234567", Map.of()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("número no verificado");
    }

    @Test
    void apagadaNoLlamaANadie() {
        ElevenLabsTelefonia sinLlave = new ElevenLabsTelefonia(true, "", "agente_1", "numero_1", "", RestClient.builder(),
                Clock.systemUTC());
        assertThat(sinLlave.activa()).isFalse();
        assertThat(new ElevenLabsTelefonia(false, "llave", "a", "n", "", RestClient.builder(), Clock.systemUTC()).activa()).isFalse();
        assertThatThrownBy(() -> sinLlave.llamar("+573001234567", Map.of())).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void leeLaRespuestaDelAnalisisYLaTranscripcion() {
        servidor.expect(requestTo(URL + "/v1/convai/conversations/conv_1")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(conversacion("done", "No"), MediaType.APPLICATION_JSON));
        Telefonia.Resultado r = telefonia.consultar("conv_1");
        assertThat(r.estado()).isEqualTo("terminada");
        assertThat(r.respuesta()).isEqualTo("no");
        assertThat(r.origen()).isEqualTo("analisis");
        assertThat(r.transcripcion()).isEqualTo("agente: ¿Recibió el agua?\nbeneficiario: No, nunca llegó.\n");
        assertThat(r.inicioUnix()).isEqualTo(1765551600L);
        assertThat(r.duracionSeg()).isEqualTo(42);
    }

    @Test
    void leeLaCantidadYElAtributoQueRecogioElAgente() {
        tools.jackson.databind.json.JsonMapper json = tools.jackson.databind.json.JsonMapper.builder().build();
        Telefonia.Resultado r = telefonia.leer(json.readTree("""
                {"status": "done", "transcript": [], "metadata": {},
                 "analysis": {"data_collection_results": {"respuesta": {"value": ""}, "cantidad": {"value": 3},
                                                          "atributo": {"value": " Postobón "}}}}"""));
        assertThat(r.respuesta()).isEqualTo("sin_confirmar");
        assertThat(r.origen()).as("trae la cantidad: la recogió el agente").isEqualTo("analisis");
        assertThat(r.cantidad()).isEqualTo(3);
        assertThat(r.atributo()).isEqualTo("Postobón");
        assertThat(ElevenLabsTelefonia.cantidad(json.readTree("\"4\""))).isEqualTo(4);
        assertThat(ElevenLabsTelefonia.cantidad(json.readTree("\"tres\""))).isNull();
        assertThat(ElevenLabsTelefonia.cantidad(json.readTree("-1"))).isNull();
        assertThat(ElevenLabsTelefonia.cantidad(json.readTree("2.5"))).isNull();
        assertThat(ElevenLabsTelefonia.cantidad(json.readTree("null"))).isNull();
    }

    @Test
    void enCursoOSinDatoClaroNoInventaRespuesta() {
        servidor.expect(requestTo(URL + "/v1/convai/conversations/c")).andRespond(withSuccess(conversacion("in-progress", "si"),
                MediaType.APPLICATION_JSON));
        servidor.expect(requestTo(URL + "/v1/convai/conversations/c")).andRespond(withSuccess(conversacion("done", "tal vez"),
                MediaType.APPLICATION_JSON));
        assertThat(telefonia.consultar("c").estado()).isEqualTo("en_curso");
        Telefonia.Resultado r = telefonia.consultar("c");
        assertThat(r.respuesta()).isEqualTo("sin_confirmar");
        assertThat(r.origen()).isEqualTo("sin_dato");
        assertThat(ElevenLabsTelefonia.normalizar(" Sí ")).isEqualTo("si");
        assertThat(ElevenLabsTelefonia.normalizar("No sabe")).isEqualTo("no_sabe");
    }

    @Test
    void elWebhookSoloEntraConFirmaVigente() {
        String cuerpo = "{\"type\":\"post_call_transcription\",\"event_timestamp\":1,\"data\":" + conversacion("done", "si") + "}";
        long t = AHORA.getEpochSecond() - 60;
        String firma = "t=%d,v0=%s".formatted(t, telefonia.hmac(t + "." + cuerpo));

        assertThat(telefonia.aviso(cuerpo, firma)).hasValueSatisfying(a -> {
            assertThat(a.conversacion()).isEqualTo("conv_1");
            assertThat(a.resultado().respuesta()).isEqualTo("si");
        });
        assertThat(telefonia.aviso(cuerpo.replace("\"si\"", "\"no\""), firma)).as("cuerpo alterado").isEmpty();
        assertThat(telefonia.aviso(cuerpo, "t=%d,v0=%s".formatted(t, "0".repeat(64)))).isEmpty();
        assertThat(telefonia.aviso(cuerpo, null)).isEmpty();
        long vieja = AHORA.getEpochSecond() - 3600;
        assertThat(telefonia.aviso(cuerpo, "t=%d,v0=%s".formatted(vieja, telefonia.hmac(vieja + "." + cuerpo)))).isEmpty();
        ElevenLabsTelefonia sinSecreto = new ElevenLabsTelefonia(true, "llave", "a", "n", "", RestClient.builder(),
                Clock.fixed(AHORA, ZoneOffset.UTC));
        assertThat(sinSecreto.aviso(cuerpo, firma)).isEmpty();
    }

    @Test
    void siNoSePudoMarcarElAvisoLaDaPorFallida() {
        String cuerpo = "{\"type\":\"call_initiation_failure\",\"data\":{\"conversation_id\":\"conv_2\",\"failure_reason\":\"busy\"}}";
        long t = AHORA.getEpochSecond();
        assertThat(telefonia.aviso(cuerpo, "t=%d,v0=%s".formatted(t, telefonia.hmac(t + "." + cuerpo))))
                .hasValueSatisfying(a -> assertThat(a.resultado().estado()).isEqualTo("fallida"));
    }

    private static String conversacion(String estado, String respuesta) {
        return """
                {"agent_id": "agente_1", "conversation_id": "conv_1", "status": "%s",
                 "metadata": {"start_time_unix_secs": 1765551600, "call_duration_secs": 42},
                 "transcript": [
                   {"role": "agent", "time_in_call_secs": 0, "message": "¿Recibió el agua?"},
                   {"role": "user", "time_in_call_secs": 3, "message": " No, nunca llegó. "},
                   {"role": "agent", "time_in_call_secs": 5, "message": null}],
                 "analysis": {"call_successful": "success", "transcript_summary": "...",
                   "data_collection_results": {"respuesta": {"data_collection_id": "respuesta", "value": "%s", "rationale": "..."}}}}
                """.formatted(estado, respuesta);
    }
}
