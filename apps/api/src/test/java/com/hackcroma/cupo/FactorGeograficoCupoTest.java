package com.hackcroma.cupo;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import org.junit.jupiter.api.Test;

/** La regla de sobreprecio usa la banda ajustada por el municipio (la mediana de prueba es $1.000.000). */
class FactorGeograficoCupoTest extends BaseDePrueba {

    private Asignacion asignarEn(String municipio, long precio) {
        return cupo.asignar(new SolicitudAsignacion(estado, agua, proveedor, municipio, "Tanque de agua 1000 litros",
                "unidad", 1, precio, "Resolución 1"), ROL);
    }

    private String alerta(long asignacionId) {
        return jdbc.queryForList("SELECT evidencia FROM alerta WHERE asignacion_id = ? AND tipo = 'sobreprecio'",
                String.class, asignacionId).stream().findFirst().orElse(null);
    }

    @Test
    void elProveedorHonestoDeBojayaPasaYElDeCaliConPrecioDeVeredaNo() {
        Asignacion bojaya = asignarEn("Bojayá, Chocó", 16 * M / 10);
        Asignacion cali = asignarEn("Cali, Valle del Cauca", 16 * M / 10);

        assertThat(bojaya.estado()).isEqualTo("aceptada");
        assertThat(alerta(bojaya.id())).isNull();
        assertThat(cali.estado()).isEqualTo("revision");
        assertThat(alerta(cali.id())).contains("Precio base", "Factor geográfico ×1,00", "Santiago de Cali", "Banda ajustada", "+60 %");
    }

    @Test
    void enBojayaTambienHayTope() {
        Asignacion abuso = asignarEn("Bojayá", 3 * M);
        assertThat(abuso.estado()).isEqualTo("revision");
        assertThat(alerta(abuso.id())).contains("×1,34", "Medellín", "Quibdó", "acceso difícil");
    }
}
