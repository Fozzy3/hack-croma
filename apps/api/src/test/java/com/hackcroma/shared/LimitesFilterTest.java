package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.shared.web.LimitesFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LimitesFilterTest {

    private final LimitesFilter filtro = new LimitesFilter(3, 1);

    @Test
    void frenaLasEscriturasDeUnaMismaIpYNoLasDeOtra() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(enviar("POST", "/asignaciones", "10.0.0.1").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse frenada = enviar("POST", "/asignaciones", "10.0.0.1");
        assertThat(frenada.getStatus()).isEqualTo(429);
        assertThat(frenada.getHeader("Retry-After")).isNotNull();
        assertThat(frenada.getContentAsString()).contains("demasiadas_peticiones");
        assertThat(enviar("POST", "/asignaciones", "10.0.0.2").getStatus()).isEqualTo(200);
        assertThat(enviar("GET", "/cuadre", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void laIaTieneSuPropioLimite() throws Exception {
        assertThat(enviar("POST", "/ai/chat", "10.0.0.1").getStatus()).isEqualTo(200);
        assertThat(enviar("POST", "/ai/chat", "10.0.0.1").getStatus()).isEqualTo(429);
        assertThat(enviar("POST", "/asignaciones", "10.0.0.1").getStatus()).isEqualTo(200);
    }

    @Test
    void unCuerpoSinTamanoDeclaradoSeRechaza() throws Exception {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", "/facturas");
        r.addHeader("Transfer-Encoding", "chunked");
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(r, respuesta, new MockFilterChain());
        assertThat(respuesta.getStatus()).isEqualTo(411);
    }

    private MockHttpServletResponse enviar(String metodo, String ruta, String ip) throws Exception {
        MockHttpServletRequest r = new MockHttpServletRequest(metodo, ruta);
        r.setRemoteAddr(ip);
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(r, respuesta, new MockFilterChain());
        return respuesta;
    }
}
