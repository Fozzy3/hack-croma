package com.hackcroma.llamadas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.Muestreo.Entrega;
import com.hackcroma.llamadas.domain.Muestreo.Regla;
import com.hackcroma.llamadas.domain.Muestreo.Seleccion;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** El sorteo se recalcula sin confiar en nuestro código: los valores esperados salen de openssl. */
class MuestreoTest {

    private static final String SEMILLA = "ab".repeat(32);

    @Test
    void coincideConOpenssl() {
        // printf %s "$SEMILLA" | sha256sum
        assertThat(Muestreo.sha256(SEMILLA)).isEqualTo("271a413bd339c5709fdceaec41f14f11e9fbfb5042d72d331c65f32b284cd09a");
        // printf 17 | openssl dgst -sha256 -hmac "$SEMILLA"  → 2c47e945…, y 0x2c47e945 mod 10000 = 277
        assertThat(Muestreo.puntaje(SEMILLA, 1)).isEqualTo(3533);
        assertThat(Muestreo.puntaje(SEMILLA, 2)).isEqualTo(3541);
        assertThat(Muestreo.puntaje(SEMILLA, 3)).isEqualTo(4870);
        assertThat(Muestreo.puntaje(SEMILLA, 17)).isEqualTo(277);
    }

    @Test
    void lasGrandesSiempreYDelRestoLoQueDiceLaSemilla() {
        List<Entrega> entregas = List.of(new Entrega(1, 10), new Entrega(2, 900), new Entrega(3, 10), new Entrega(17, 10));
        List<Seleccion> s = Muestreo.seleccionar(SEMILLA, new Regla(500, 10), entregas);
        assertThat(s).extracting(Seleccion::facturaId).containsExactly(2L, 17L);
        assertThat(s).extracting(Seleccion::motivo).containsExactly("monto", "azar");
        assertThat(Muestreo.seleccionar(SEMILLA, new Regla(500, 0), entregas)).extracting(Seleccion::facturaId).containsExactly(2L);
        assertThat(Muestreo.seleccionar(SEMILLA, new Regla(500, 100), entregas)).hasSize(4);
    }

    @Test
    void esDeterministaYOtraSemillaDaOtraSeleccion() {
        List<Entrega> entregas = LongStream.rangeClosed(1, 10_000).mapToObj(i -> new Entrega(i, 1)).toList();
        Regla regla = new Regla(1_000, 10);
        List<Seleccion> una = Muestreo.seleccionar(SEMILLA, regla, entregas);
        assertThat(Muestreo.seleccionar(SEMILLA, regla, entregas)).isEqualTo(una);
        assertThat(una.size()).as("cerca del 10 %%").isBetween(900, 1_100);
        assertThat(Muestreo.seleccionar(Muestreo.semilla(), regla, entregas)).isNotEqualTo(una);
    }

    @Test
    void elPesoMultiplicaElUmbralYSeRecalculaConOpenssl() {
        Regla regla = new Regla(500, 10);
        // puntaje(1) = 3533: con peso 1 (umbral 1000) no sale; con peso 4 (umbral 4000) sí.
        assertThat(Muestreo.seleccionar(SEMILLA, regla, List.of(new Entrega(1, 10)))).isEmpty();
        assertThat(Muestreo.seleccionar(SEMILLA, regla, List.of(new Entrega(1, 10, 4, List.of("x")))))
                .containsExactly(new Seleccion(1, 10, "azar", 3533, 4, 4000));
        assertThat(Muestreo.umbral(new Regla(500, 30), 6)).as("nunca pasa de siempre").isEqualTo(10_000);
        assertThatThrownBy(() -> new Entrega(1, 10, 0, List.of())).isInstanceOf(IllegalArgumentException.class);
        // printf '1:4\n2:1\n' | sha256sum
        assertThat(Muestreo.huellaPesos(List.of(new Entrega(1, 10, 4, List.of()), new Entrega(2, 10))))
                .isEqualTo(Muestreo.sha256("1:4\n2:1\n"));
    }

    @Test
    void conPesosSigueSiendoDeterministaYLosRiesgososSalenMas() {
        Regla regla = new Regla(1_000_000, 10);
        List<Entrega> entregas = LongStream.rangeClosed(1, 10_000)
                .mapToObj(i -> new Entrega(i, 1, i % 2 == 0 ? 3 : 1, List.of())).toList();
        List<Seleccion> una = Muestreo.seleccionar(SEMILLA, regla, entregas);
        assertThat(Muestreo.seleccionar(SEMILLA, regla, entregas)).isEqualTo(una);
        long pesadas = una.stream().filter(s -> s.peso() == 3).count();
        long livianas = una.size() - pesadas;
        assertThat(livianas).as("10 %% de 5000").isBetween(400L, 600L);
        assertThat(pesadas).as("30 %% de 5000").isBetween(1_300L, 1_700L);
        assertThat(una).allSatisfy(s -> assertThat(s.puntaje()).isLessThan(s.umbral()));
    }

    @Test
    void laSemillaEsAlAzarYLaReglaTieneLimites() {
        assertThat(Muestreo.semilla()).matches("[0-9a-f]{64}").isNotEqualTo(Muestreo.semilla());
        assertThatThrownBy(() -> new Regla(0, 10)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Regla(1, 101)).isInstanceOf(IllegalArgumentException.class);
        assertThat(Muestreo.huellaEntregas(List.of(new Entrega(1, 5)))).isEqualTo(Muestreo.sha256("1:5\n"));
    }
}
