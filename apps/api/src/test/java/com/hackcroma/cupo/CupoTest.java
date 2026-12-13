package com.hackcroma.cupo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.Rubro;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

/** Las reglas C1 a C9 de docs/requerimientos.md, contra la base de pruebas. */
class CupoTest extends BaseDePrueba {

    @Autowired
    private LedgerService ledger;

    @Test
    void elEjemploDelDocumento() {
        assertThat(pedir(280).activa()).isTrue();
        assertThat(rubro().disponible()).isEqualTo(20 * M);

        Asignacion bloqueada = pedir(50);
        assertThat(bloqueada.activa()).isFalse();
        assertThat(bloqueada.regla()).isEqualTo("C1");
        assertThat(bloqueada.faltante()).isEqualTo(30 * M);
        assertThat(rubro().asignado()).isEqualTo(280 * M);

        comprometer(estado, 200);
        assertThat(rubro().tope()).isEqualTo(360 * M);
        assertThat(pedir(50).activa()).isTrue();

        long retirable = jdbc.queryForObject("SELECT min(id) FROM compromiso", Long.class);
        comprometer(estado, 700);
        cupo.retirar(retirable, null, "El actor retira su aporte", ROL);
        assertThat(cupo.cuadre().total()).isEqualTo(900 * M);
        assertThat(rubro().excedente()).isEqualTo(60 * M);
        assertThat(rubro().asignado()).as("se respeta lo ya asignado").isEqualTo(330 * M);
        assertThat(pedir(1).activa()).isFalse();

        cupo.moverPuntos(null, agua, 700, "Desbloquear agua", ROL);
        assertThat(rubro().tope()).isEqualTo(333 * M);
        assertThat(rubro().disponible()).isEqualTo(3 * M);
        assertThat(rubro().excedente()).isZero();
    }

    @Test
    void unActorNoAsignaMasDeLoQueComprometio() {
        long ong = cupo.crearActor("ONG de prueba", "ong", ROL);
        comprometer(ong, 10);

        Asignacion bloqueada = cupo.asignar(solicitud(ong, 15), ROL);

        assertThat(bloqueada.regla()).isEqualTo("C2");
        assertThat(bloqueada.faltante()).isEqualTo(5 * M);
    }

    @Test
    void losPorcentajesNoPasanDeCien() {
        assertThatThrownBy(() -> cupo.crearRubro("Salud", 1001, "", ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("C3"));
        assertThatThrownBy(() -> cupo.moverPuntos(null, agua, 1001, "De más", ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("C3"));
    }

    @Test
    void noSeQuitanPuntosPorDebajoDeLoAsignado() {
        pedir(280);
        assertThatThrownBy(() -> cupo.moverPuntos(agua, null, 300, "Recorte", ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("C7"));
        assertThat(rubro().porcentajePb()).isEqualTo(3000);
    }

    @Test
    void dosAsignacionesSimultaneasNoUsanElMismoSaldo() {
        pedir(280);
        CountDownLatch salida = new CountDownLatch(1);
        List<CompletableFuture<Asignacion>> intentos = java.util.stream.IntStream.range(0, 8)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> {
                    esperar(salida);
                    return pedir(15);
                })).toList();
        salida.countDown();

        long aceptadas = intentos.stream().map(CompletableFuture::join).filter(Asignacion::activa).count();

        assertThat(aceptadas).isEqualTo(1);
        assertThat(rubro().asignado()).isEqualTo(295 * M);
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void cadaMovimientoQuedaSelladoInclusoElBloqueado() {
        int antes = ledger.chain().size();
        pedir(301);
        cupo.moverPuntos(null, agua, 100, "Ajuste de prueba", ROL);

        var nuevos = ledger.chain().subList(antes, ledger.chain().size());
        assertThat(nuevos).hasSize(2);
        assertThat(nuevos.get(0).content()).contains("bloqueada", "C1");
        assertThat(nuevos.get(1).content()).contains("3000 -> 3100", "Ajuste de prueba", ROL);
    }

    @Test
    void sinActoQueJustifiqueNoHayAsignacion() {
        var sinActo = new SolicitudAsignacion(estado, agua, proveedor, "Pereira", "Agua en bloque", "unidad", 1, M, " ");
        assertThatThrownBy(() -> cupo.asignar(sinActo, ROL)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unCompromisoSinVerificarNoMueveLosTopes() {
        long donante = cupo.crearActor("Donante", "privado", ROL);
        long id = cupo.comprometer(donante, 2_000 * M, "x", "ordenador");
        assertThat(rubro().tope()).isEqualTo(300 * M);
        assertThat(cupo.asignar(solicitud(donante, 1), ROL).regla()).isEqualTo("C2");

        assertThatThrownBy(() -> cupo.verificar(id, "ordenador")).isInstanceOf(ResponseStatusException.class);
        cupo.verificar(id, ROL);
        assertThat(rubro().tope()).isEqualTo(900 * M);
        assertThatThrownBy(() -> cupo.verificar(id, ROL)).isInstanceOf(IllegalArgumentException.class);

        long pendiente = cupo.comprometer(donante, 5 * M, "y", "ordenador");
        cupo.retirar(pendiente, null, "Se registró por error", "ordenador");
        assertThat(cupo.cuadre().total()).isEqualTo(3_000 * M);
    }

    @Test
    void noSeRetiraLoQueYaEstaContratado() {
        pedir(200);
        long id = jdbc.queryForObject("SELECT min(id) FROM compromiso", Long.class);
        assertThatThrownBy(() -> cupo.retirar(id, null, "Cambio de planes", ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> {
                    assertThat(e.regla()).isEqualTo("C10");
                    assertThat(e.faltante()).isEqualTo(200 * M);
                });
        assertThat(cupo.cuadre().total()).isEqualTo(1_000 * M);

        cupo.retirar(id, 800 * M, "Solo lo libre", ROL);
        assertThat(cupo.cuadre().total()).isEqualTo(200 * M);
        assertThat(rubro().excedente()).as("baja el tope y se respeta el contrato").isEqualTo(140 * M);
        for (long malo : new long[] {0, -1, 201 * M}) {
            assertThatThrownBy(() -> cupo.retirar(id, malo, "x", ROL)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void anularUnContratoDevuelveSuCupo() {
        long id = pedir(280).id();
        cupo.anular(id, "El proveedor no puede entregar", ROL);
        assertThat(rubro().asignado()).isZero();
        assertThat(pedir(300).activa()).isTrue();
        assertThatThrownBy(() -> cupo.anular(id, "Otra vez", ROL)).isInstanceOf(IllegalArgumentException.class);
        assertThat(ledger.verify().valid()).isTrue();
    }

    private Asignacion pedir(long millones) {
        return cupo.asignar(solicitud(estado, millones), ROL);
    }

    private SolicitudAsignacion solicitud(long actor, long millones) {
        return new SolicitudAsignacion(actor, agua, proveedor, "Pereira", "Agua en bloque", "unidad", millones, M,
                "Resolución de prueba 001");
    }

    private Rubro rubro() {
        Cuadre cuadre = cupo.cuadre();
        return cuadre.rubros().stream().filter(r -> r.id() == agua).findFirst().orElseThrow();
    }

    private static void esperar(CountDownLatch salida) {
        try {
            salida.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
