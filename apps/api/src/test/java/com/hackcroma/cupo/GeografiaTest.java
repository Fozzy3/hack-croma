package com.hackcroma.cupo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.cupo.domain.BandaPrecio;
import com.hackcroma.cupo.domain.Geografia;
import com.hackcroma.cupo.domain.Geografia.Factor;
import com.hackcroma.cupo.domain.Geografia.Municipio;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** El factor geográfico: acotado, determinista y con el orden que uno esperaría en el mapa. */
class GeografiaTest {

    private static Factor factor(String municipio) {
        return Geografia.factor(municipio).orElseThrow(() -> new AssertionError("no ubicó " + municipio));
    }

    @Test
    void caliEsCasiUnoYBojayaEsAlto() {
        assertThat(factor("Cali").factor()).isEqualTo(1.00);
        assertThat(factor("Bogotá, D.C.").factor()).isEqualTo(1.00);
        Factor bojaya = factor("Bojayá, Chocó");
        assertThat(bojaya.factor()).isBetween(1.25, 1.45);
        assertThat(bojaya.accesoDificil()).isTrue();
        assertThat(bojaya.hub()).isEqualTo("Medellín");
        assertThat(bojaya.capital()).isEqualTo("Quibdó");
        assertThat(bojaya.razon()).contains("Medellín", "Quibdó", "acceso difícil");
        assertThat(factor("Leticia").factor()).isGreaterThan(bojaya.factor());
    }

    @Test
    void todoMunicipioQuedaEntreUnoYElTope() {
        double tope = Geografia.parametros().tope();
        List<String> fuera = new ArrayList<>();
        for (String m : List.of("Mitú", "Leticia", "Inírida", "Puerto Carreño", "San Andrés, Archipiélago", "Nuquí, Chocó",
                "Medellín", "Barranquilla", "Pasto", "Tumaco", "Pereira, Risaralda")) {
            double f = factor(m).factor();
            if (f < 1.0 || f > tope) {
                fuera.add(m + "=" + f);
            }
        }
        assertThat(fuera).isEmpty();
        // Aun en el punto más lejano posible del país.
        assertThat(Geografia.factor(new Municipio("Ninguno", "Amazonas", -4.2, -81.7)).factor()).isLessThanOrEqualTo(tope);
    }

    @Test
    void esDeterministaYConfigurable() {
        assertThat(factor("Bojayá")).isEqualTo(factor("Bojayá, Chocó"));
        Geografia.Parametros antes = Geografia.parametros();
        try {
            Geografia.configurar(new Geografia.Parametros(60, 540, 0.25, 20, 180, 0.10, 0.25, 1.20));
            assertThat(factor("Leticia").factor()).isEqualTo(1.20);
        } finally {
            Geografia.configurar(antes);
        }
        assertThatThrownBy(() -> new Geografia.Parametros(60, 540, 0.25, 20, 180, 0.10, 0.25, 0.9))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sinUnSoloMunicipioNoHayFactor() {
        assertThat(Geografia.factor("Armenia")).isEmpty();
        assertThat(factor("Armenia, Quindío").departamento()).isEqualTo("Quindío");
        assertThat(Geografia.factor("Pueblo inventado")).isEmpty();
        assertThat(Geografia.factor((String) null)).isEmpty();
    }

    @Test
    void laBandaAjustadaDejaPasarAlRemotoYFrenaAlDeLaCiudad() {
        long base = 1_000_000;
        long cotizado = 1_600_000; // 60 % sobre la mediana: sobreprecio con la banda plana
        BandaPrecio bojaya = BandaPrecio.de(base, "Bojayá, Chocó");
        BandaPrecio cali = BandaPrecio.de(base, "Cali, Valle del Cauca");
        assertThat(bojaya.excede(cotizado)).isFalse();
        assertThat(cali.excede(cotizado)).isTrue();
        assertThat(cali.explicar(cotizado, "Tanque")).contains("Factor geográfico ×1,00", "Banda ajustada", "+60 %");
        assertThat(BandaPrecio.de(base, "Pueblo inventado").explicar(cotizado, "Tanque")).contains("Sin factor geográfico");
    }
}
