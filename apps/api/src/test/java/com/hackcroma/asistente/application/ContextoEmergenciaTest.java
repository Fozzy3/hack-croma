package com.hackcroma.asistente.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.BaseDePrueba;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** El estado que ve el modelo sale de los mismos servicios que la página, y cabe en el prompt. */
class ContextoEmergenciaTest extends BaseDePrueba {

    @Autowired
    ContextoEmergencia contexto;

    @Test
    void resumeCupoRubrosActoresYProveedores() {
        asignar(proveedor, 10, 1_000_000);
        for (int i = 0; i < 40; i++) {
            proveedores.inscribir(solicitud("9990001%02d".formatted(i), "Calle " + (i + 2)), ROL);
        }

        String resumen = contexto.resumen();

        assertThat(resumen).contains("$ 1.000.000.000", "Agua: 30 %", "$ 300.000.000", "$ 290.000.000",
                "Entidad de prueba", "Empresa 999000001", "ALERTAS ABIERTAS", "FACTURAS", "más que no caben");
        assertThat(resumen.length()).isLessThanOrEqualTo(ContextoEmergencia.MAXIMO);
    }

    @Test
    void recortaEnUnRenglonEntero() {
        String largo = "renglón de prueba\n".repeat(400);
        String recortado = ContextoEmergencia.recortar(largo);
        assertThat(recortado.length()).isLessThanOrEqualTo(ContextoEmergencia.MAXIMO);
        assertThat(recortado).endsWith("(recortado: hay más datos que no caben aquí)\n");
        assertThat(ContextoEmergencia.porcentaje(3050)).isEqualTo("30,5 %");
    }
}
