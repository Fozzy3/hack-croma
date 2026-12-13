package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** k = 5: de 1 a 4 sale «<5»; el 0 y desde 5, tal cual. Con total publicado, ninguna celda se despeja restando. */
class KAnonimatoTest {

    @Test
    void ocultaDeUnoACuatro() {
        assertThat(KAnonimato.celda(0)).isEqualTo(0L);
        assertThat(KAnonimato.celda(1)).isEqualTo("<5");
        assertThat(KAnonimato.celda(4)).isEqualTo("<5");
        assertThat(KAnonimato.celda(5)).isEqualTo(5L);
        assertThat(KAnonimato.celda((Object) null)).isNull();
        assertThat(KAnonimato.celda((Object) 3)).isEqualTo("<5");
    }

    @Test
    void unaSolaCeldaOcultaArrastraLaMenorVisible() {
        // Total 30 publicado: si solo se ocultara el 2, saldría de 30 - 20 - 8.
        assertThat(KAnonimato.grupo(List.of(20L, 8L, 2L))).containsExactly(20L, "≥5", "<5");
        // Dos ocultas ya no se despejan una a una.
        assertThat(KAnonimato.grupo(List.of(20L, 3L, 2L))).containsExactly(20L, "<5", "<5");
        // Los ceros no cuentan como celda visible que proteja.
        assertThat(KAnonimato.grupo(List.of(0L, 3L))).containsExactly(0L, "<5");
        assertThat(KAnonimato.grupo(List.of(7L, 9L))).containsExactly(7L, 9L);
    }

    @Test
    void suprimeLosCamposDeUnaFila() {
        Map<String, Object> fila = new LinkedHashMap<>(Map.of("reportes", 3L, "vecinos", 6, "municipio", "Pereira"));
        KAnonimato.suprimir(fila, "reportes", "vecinos", "noExiste");
        assertThat(fila).containsEntry("reportes", "<5").containsEntry("vecinos", 6L).containsEntry("municipio", "Pereira")
                .doesNotContainKey("noExiste");
    }
}
