package com.hackcroma.cupo;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.cupo.domain.PreciosReferencia;
import com.hackcroma.cupo.infrastructure.web.PreciosController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PreciosControllerTest {

    private final PreciosReferencia precios = mock(PreciosReferencia.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<PreciosReferencia> proveedor = mock(ObjectProvider.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new PreciosController(proveedor))
            .setControllerAdvice(new ApiErrorHandler()).build();

    @Test
    void mismaCotizacionPasaEnBojayaYNoEnCali() throws Exception {
        when(proveedor.getIfAvailable()).thenReturn(precios);
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.of(new PreciosReferencia.Referencia("Tanque 1000 L", 1_000_000)));

        mvc.perform(get("/precios/ajustado").param("item", "Tanque").param("unidad", "unidad")
                        .param("municipio", "Bojayá, Chocó").param("precio", "1600000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.factor.factor").value(1.34))
                .andExpect(jsonPath("$.fuente").value("mediana de la Tienda Virtual (TVEC)"))
                .andExpect(jsonPath("$.ajustada").value(1_340_000))
                .andExpect(jsonPath("$.sobreprecio").value(false))
                .andExpect(jsonPath("$.sobreprecioPlano").value(true));

        mvc.perform(get("/precios/ajustado").param("item", "Tanque").param("unidad", "unidad")
                        .param("municipio", "Cali").param("precio", "1600000"))
                .andExpect(jsonPath("$.factor.factor").value(1.0))
                .andExpect(jsonPath("$.sobreprecio").value(true));
    }

    @Test
    void sinTiendaVirtualUsaLaBaseEscritaYSinMunicipioDa404() throws Exception {
        when(proveedor.getIfAvailable()).thenReturn(null);
        mvc.perform(get("/precios/ajustado").param("item", "Tanque").param("unidad", "unidad").param("municipio", "Bojayá"))
                .andExpect(jsonPath("$.fuente").isEmpty())
                .andExpect(jsonPath("$.aviso").isNotEmpty());
        mvc.perform(get("/precios/ajustado").param("item", "Tanque").param("unidad", "unidad").param("municipio", "Bojayá")
                        .param("base", "500000"))
                .andExpect(jsonPath("$.fuente").value("precio base escrito a mano"))
                .andExpect(jsonPath("$.ajustada").value(670_000));
        mvc.perform(get("/precios/ajustado").param("item", "Tanque").param("unidad", "unidad").param("municipio", "Narnia"))
                .andExpect(status().isNotFound());
    }
}
