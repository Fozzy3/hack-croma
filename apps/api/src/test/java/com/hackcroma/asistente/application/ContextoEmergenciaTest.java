package com.hackcroma.asistente.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.SolicitudFactura;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** El estado que ve el modelo sale de los mismos servicios que la página, y cabe en el prompt. */
class ContextoEmergenciaTest extends BaseDePrueba {

    @Autowired
    ContextoEmergencia contexto;

    @Autowired
    FacturaService facturas;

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
    void unaFacturaBloqueadaNoFiguraListaParaPagar() {
        long contrato = asignar(proveedor, 10, M).id();
        // El CUFE en ceros no existe en la DIAN simulada.
        facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-1", "0".repeat(96), LocalDate.of(2026, 8, 20),
                1, M, null, null), ROL);

        assertThat(contexto.resumen()).contains("pago frenado: el control la bloqueó, regla F6").doesNotContain("lista para pagar");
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
