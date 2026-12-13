package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.persistence.ProveedoresWarehouse;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ProveedoresWarehouseTest {

    private final AnalisisDb db = mock(AnalisisDb.class);
    private final ProveedoresWarehouse registro = new ProveedoresWarehouse(db);

    @Test
    void sinWarehouseNoRespondeYLasFicticiasNoSeBuscan() {
        assertThat(registro.consultar("900123456")).isEmpty();
        when(db.configurada()).thenReturn(true);
        assertThat(registro.consultar("999000006")).as("las ficticias las responde el registro simulado").isEmpty();
    }

    @Test
    void unEdificioDeOficinasNoEsSenal() {
        Map<String, Object> fila = new HashMap<>(Map.of("contratos", 3L, "multas", 0L, "misma_direccion", 45L, "corte", "2026-12-01"));
        fila.put("fecha_matricula", null);
        when(db.configurada()).thenReturn(true);
        when(db.one(anyString(), anyMap())).thenReturn(Optional.of(fila));
        assertThat(registro.consultar("900123456")).hasValueSatisfying(v -> {
            assertThat(v.contratos()).isEqualTo(3);
            assertThat(v.matricula()).isNull();
            assertThat(v.mismaDireccion()).isZero();
        });
    }
}
