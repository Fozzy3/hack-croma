package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.persistence.PreciosWarehouse;
import com.hackcroma.cupo.domain.PreciosReferencia.Referencia;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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
        when(db.list(anyString(), anyMap())).thenReturn(List.of(fila("TANQUE", 12, "1100000.5")));
        assertThat(precios.mediana("Tanque", "unidad")).contains(new Referencia("TANQUE", 1_100_001));
    }

    @Test
    void encuentraElItemEscritoDeOtraManeraPeroNoOtroTamano() {
        when(db.configurada()).thenReturn(true);
        when(db.list(anyString(), anyMap())).thenReturn(List.of(fila("TANQUE DE AGUA 500 LITROS", 90, "300000"),
                fila("Tapa para tanque de agua", 80, "20000"), fila("TANQUE AGUA 2000 LITROS", 5, "1000000")));
        assertThat(precios.mediana("Tanques de agua de 2.000 litros", "unidad"))
                .contains(new Referencia("TANQUE AGUA 2000 LITROS", 1_000_000));
        assertThat(precios.mediana("Tanques sépticos industriales", "unidad")).isEmpty();
    }

    /** Quien llama lo convierte en la alerta «precio sin verificar»: callarlo sería aceptar a ciegas. */
    @Test
    void siLaConsultaFallaLoDice() {
        when(db.configurada()).thenReturn(true);
        when(db.list(anyString(), anyMap())).thenThrow(new IllegalStateException("no responde"));
        assertThatThrownBy(() -> precios.mediana("Tanque", "unidad")).isInstanceOf(IllegalStateException.class);
    }

    private static Map<String, Object> fila(String item, long n, String mediana) {
        return Map.of("item", item, "n", n, "mediana", new BigDecimal(mediana));
    }
}
