package com.hackcroma.shared.vivo;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * `/vivo` acepta el handshake solo desde los mismos orígenes que CORS (`app.cors-origins`): otra página no puede
 * escuchar con la sesión del usuario. Un cliente sin `Origin` (un script) pasa, como pasa con un GET cualquiera; en
 * producción igual tiene que atravesar el forward_auth de Caddy. La IP sale de X-Forwarded-For
 * (`forward-headers-strategy: framework`), la misma que usa LimitesFilter.
 */
@Configuration
@EnableWebSocket
public class VivoConfig implements WebSocketConfigurer {

    private final Vivo vivo;
    private final String[] origenes;

    public VivoConfig(Vivo vivo, @Value("${app.cors-origins}") String csv) {
        this.vivo = vivo;
        this.origenes = csv.split("\\s*,\\s*");
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registro) {
        registro.addHandler(vivo, "/vivo").setAllowedOrigins(origenes).addInterceptors(new PorIp(vivo));
    }

    /** Guarda la IP en la sesión y corta con 429 a la que ya tiene demasiadas conexiones abiertas. */
    record PorIp(Vivo vivo) implements HandshakeInterceptor {

        @Override
        public boolean beforeHandshake(ServerHttpRequest pedido, ServerHttpResponse respuesta, WebSocketHandler destino,
                                       Map<String, Object> atributos) {
            String ip = pedido instanceof ServletServerHttpRequest s ? s.getServletRequest().getRemoteAddr()
                    : pedido.getRemoteAddress() == null ? "?" : pedido.getRemoteAddress().getHostString();
            if (!vivo.hayCupo(ip)) {
                respuesta.setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                return false;
            }
            atributos.put(Vivo.IP, ip);
            return true;
        }

        @Override
        public void afterHandshake(ServerHttpRequest pedido, ServerHttpResponse respuesta, WebSocketHandler destino,
                                   Exception error) {
        }
    }
}
