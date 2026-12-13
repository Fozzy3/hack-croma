package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.shared.modo.ModoDatos;
import com.hackcroma.shared.modo.SoloLectura;
import com.hackcroma.shared.web.SoloLecturaFilter;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class SoloLecturaFilterTest {

    private static int estado(String modo, String metodo, String ruta, String quien) throws Exception {
        SoloLecturaFilter filtro = new SoloLecturaFilter(new SoloLectura(new ModoDatos(modo), "ana@ejemplo.org"));
        MockHttpServletRequest pedido = new MockHttpServletRequest(metodo, ruta);
        if (quien != null) {
            pedido.addHeader("Remote-User", quien);
        }
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        filtro.doFilter(pedido, respuesta, new MockFilterChain());
        return respuesta.getStatus();
    }

    @Test
    void conGoogleLosDatosRealesSoloSeLeen() throws Exception {
        assertThat(estado("real", "POST", "/asignaciones", "otro@gmail.com")).isEqualTo(403);
        assertThat(estado("real", "GET", "/asignaciones", "otro@gmail.com")).isEqualTo(200);
    }

    @Test
    void losEscritoresDeLaListaSiRegistran() throws Exception {
        assertThat(estado("real", "POST", "/asignaciones", "Ana@Ejemplo.org")).isEqualTo(200);
    }

    @Test
    void elAsistenteLaVeeduriaYLaConfirmacionCiudadanaQuedanAbiertos() throws Exception {
        assertThat(estado("real", "POST", "/asistente", "otro@gmail.com")).isEqualTo(200);
        assertThat(estado("real", "POST", "/veeduria/reportes", "otro@gmail.com")).isEqualTo(200);
        assertThat(estado("real", "POST", "/entregas/confirmar/abc", "otro@gmail.com")).isEqualTo(200);
    }

    @Test
    void laDemoYSinIdentidadNoCambian() throws Exception {
        assertThat(estado("demo", "POST", "/asignaciones", "otro@gmail.com")).isEqualTo(200);
        assertThat(estado("real", "POST", "/asignaciones", "demo")).isEqualTo(200);
        assertThat(estado("real", "POST", "/asignaciones", null)).isEqualTo(200);
    }
}
