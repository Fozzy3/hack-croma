package com.hackcroma.ai.infrastructure.deepinfra;

import com.hackcroma.ai.AiModule;
import com.hackcroma.shared.web.Sonda;
import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Pide la lista de modelos: no gasta créditos. Dice que el proveedor responde, no que la llave tenga saldo. */
@Component
@AiModule
class IaHealthIndicator extends Sonda {

    private final DeepInfraProperties props;
    private final RestClient cliente;

    IaHealthIndicator(DeepInfraProperties props, RestClient deepInfraRestClient) {
        super("DEGRADADO");
        this.props = props;
        JdkClientHttpRequestFactory corta = new JdkClientHttpRequestFactory();
        corta.setReadTimeout(Duration.ofSeconds(3));
        this.cliente = deepInfraRestClient.mutate().requestFactory(corta).build();
    }

    @Override
    protected boolean configurado() {
        return props.configured();
    }

    @Override
    protected void probar() {
        cliente.get().uri("/models").retrieve().toBodilessEntity();
    }
}
