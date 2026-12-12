package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

class EnterosTest extends BaseDePrueba {

    @Autowired
    private JsonMapper json;

    /** Por defecto Jackson convierte 1.5 en 1 sin avisar. */
    @Test
    void unDecimalSeRechazaEnVezDeRecortarse() {
        assertThatThrownBy(() -> json.readValue("{\"cantidad\":1.5}", SolicitudRecibido.class)).isInstanceOf(JacksonException.class);
    }
}
