package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.persistence.PreciosWarehouse;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PreciosWarehouseTest {

    private final AnalisisDb db = mock(AnalisisDb.class);
    private final PreciosWarehouse precios = new PreciosWarehouse(db);

    @Test
    void sinWarehouseNoHayReferencia() {
        assertThat(precios.mediana("Tanque", "unidad")).isEmpty();
    }

    @Test
    void redondeaLaMedianaAPesos() {
        when(db.configurada()).thenReturn(true);
        when(db.one(anyString(), anyMap())).thenReturn(Optional.of(Map.of("mediana", new BigDecimal("1100000.5"))));
        assertThat(precios.mediana("Tanque", "unidad")).contains(1_100_001L);
    }

    /** Quien llama lo convierte en la alerta «precio sin verificar»: callarlo sería aceptar a ciegas. */
    @Test
    void siLaConsultaFallaLoDice() {
        when(db.configurada()).thenReturn(true);
        when(db.one(anyString(), anyMap())).thenThrow(new IllegalStateException("no responde"));
        assertThatThrownBy(() -> precios.mediana("Tanque", "unidad")).isInstanceOf(IllegalStateException.class);
    }
}
