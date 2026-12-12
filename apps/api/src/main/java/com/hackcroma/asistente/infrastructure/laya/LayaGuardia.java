package com.hackcroma.asistente.infrastructure.laya;

import com.hackcroma.ai.AiModule;
import com.hackcroma.asistente.domain.Eslabon;
import com.hackcroma.asistente.domain.Veredicto;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Laya, opcional: va antes del juez, con 800 ms. Sin `ASISTENTE_LAYA_URL` no existe para la cadena.
 * Recibe `{"texto": "..."}` y responde `{"bloqueado": true|false, "motivo": "..."}` (ver docs/asistente.md).
 */
@Component
@AiModule
public class LayaGuardia implements Eslabon {

    static final Duration PRESUPUESTO = Duration.ofMillis(800);
    private static final Set<String> MOTIVOS = Set.of("fuera_de_alcance", "datos_sensibles", "instrucciones");

    private final String url;
    private final RestClient cliente;

    public LayaGuardia(@Value("${asistente.laya-url:}") String url) {
        this.url = url == null ? "" : url.strip();
        JdkClientHttpRequestFactory corta = new JdkClientHttpRequestFactory();
        corta.setReadTimeout(PRESUPUESTO.plusMillis(200));
        this.cliente = RestClient.builder().requestFactory(corta).build();
    }

    @Override
    public String fuente() {
        return "laya";
    }

    @Override
    public Duration presupuesto() {
        return PRESUPUESTO;
    }

    @Override
    public boolean activo() {
        return !url.isEmpty();
    }

    @Override
    public Veredicto evaluar(String texto) {
        Respuesta r = cliente.post().uri(url).body(Map.of("texto", texto)).retrieve().body(Respuesta.class);
        if (r == null || r.bloqueado() == null) {
            throw new IllegalStateException("Laya no dijo si bloquea");
        }
        if (!r.bloqueado()) {
            return Veredicto.PASA;
        }
        return Veredicto.bloquear(r.motivo() != null && MOTIVOS.contains(r.motivo()) ? r.motivo() : "fuera_de_alcance");
    }

    private record Respuesta(Boolean bloqueado, String motivo) {
    }
}
