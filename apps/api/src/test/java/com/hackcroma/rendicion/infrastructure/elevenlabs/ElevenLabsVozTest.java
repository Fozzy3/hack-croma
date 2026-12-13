package com.hackcroma.rendicion.infrastructure.elevenlabs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ElevenLabsVozTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://api.elevenlabs.io");
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();

    @Test
    void sinLlaveSinVozOApagadaNoLlama() {
        assertThat(new ElevenLabsVoz(true, "", "voz", "m", builder).activa()).isFalse();
        assertThat(new ElevenLabsVoz(true, "llave", " ", "m", builder).activa()).isFalse();
        ElevenLabsVoz apagada = new ElevenLabsVoz(false, "llave", "voz", "m", builder);
        assertThat(apagada.activa()).isFalse();
        assertThat(apagada.sintetizar("hola")).isEmpty();
        servidor.verify();
    }

    @Test
    void pideElMp3ConLaVozYElModelo() {
        servidor.expect(requestTo("https://api.elevenlabs.io/v1/text-to-speech/voz123?output_format=mp3_44100_128"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("xi-api-key", "llave"))
                .andExpect(content().json("{\"text\":\"Hola Pereira.\",\"model_id\":\"eleven_multilingual_v2\"}"))
                .andRespond(withSuccess(new byte[] {0x49, 0x44, 0x33}, MediaType.valueOf("audio/mpeg")));
        ElevenLabsVoz voz = new ElevenLabsVoz(true, "llave", "voz123", "", builder);
        assertThat(voz.sintetizar("Hola Pereira.")).hasValueSatisfying(b -> assertThat(b).containsExactly(0x49, 0x44, 0x33));
        servidor.verify();
    }

    @Test
    void siFallaSigueSinAudio() {
        servidor.expect(requestTo("https://api.elevenlabs.io/v1/text-to-speech/voz123?output_format=mp3_44100_128"))
                .andRespond(withServerError());
        assertThat(new ElevenLabsVoz(true, "llave", "voz123", "m", builder).sintetizar("Hola.")).isEmpty();
    }
}
