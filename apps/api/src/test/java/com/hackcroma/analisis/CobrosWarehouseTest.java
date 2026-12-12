package com.hackcroma.analisis;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.analisis.infrastructure.persistence.CobrosWarehouse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CobrosWarehouseTest {

    private static final String CUFE = "a1".repeat(48);

    private final AnalisisDb db = mock(AnalisisDb.class);
    private final CobrosWarehouse cobros = new CobrosWarehouse(db, new AnalisisService(db));

    @Test
    void diceEnQueContratoYaSeCobro() {
        assertThat(cobros.disponible(CUFE)).isFalse();
        when(db.configurada()).thenReturn(true);
        assertThat(cobros.disponible(CUFE)).isTrue();
        assertThat(cobros.buscar(CUFE)).isEmpty();

        Map<String, Object> pago = Map.of("id_contrato", "CO1.PCCNTR.123", "entidad", "ALCALDIA X");
        when(db.list(contains("fact_pago"), anyMap())).thenReturn(List.of(pago, pago));
        assertThat(cobros.buscar(CUFE)).contains("el contrato CO1.PCCNTR.123 de ALCALDIA X y en otros 1 pagos");
    }
}
