package com.hackcroma.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class CodigoErrorTest {

    /** Las que frenan con un 409 (docs/reglas.md). U4 no está: manda a revisión, no bloquea. */
    private static final List<String> BLOQUEAN = List.of("C1", "C2", "C3", "C7", "C10", "P1", "P2", "P3", "U1", "U2", "U3",
            "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10");

    @Test
    void cadaReglaQueBloqueaTieneSuPropioCodigo() {
        assertThat(BLOQUEAN).extracting(CodigoError::deRegla).doesNotHaveDuplicates()
                .doesNotContain(CodigoError.REGLA_INCUMPLIDA).allMatch(c -> c.http == 409);
    }

    @Test
    void endosoYReclamoNoSeConfunden() {
        assertThat(Arrays.asList(CodigoError.deRegla("F8").codigo(), CodigoError.deRegla("F9").codigo()))
                .containsExactly("factura_endosada", "factura_con_reclamo");
        assertThat(CodigoError.deRegla("X99").codigo()).isEqualTo("regla_incumplida");
    }
}
