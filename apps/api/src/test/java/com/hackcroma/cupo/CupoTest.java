package com.hackcroma.cupo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.Rubro;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/** Las reglas C1 a C9 de docs/requerimientos.md, contra la base de pruebas. */
@SpringBootTest
class CupoTest {

    private static final long M = 1_000_000;
    private static final String ROL = "coordinador";

    @Autowired
    private CupoService cupo;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private JdbcTemplate jdbc;

    private long estado;
    private long agua;

    @BeforeEach
    void mil_millones_con_30_por_ciento_para_agua() {
        jdbc.execute("TRUNCATE asignacion, compromiso, actor, rubro, ledger_entries RESTART IDENTITY CASCADE");
        estado = cupo.crearActor("Entidad de prueba", "publico", ROL);
        cupo.comprometer(estado, 1_000 * M, "CDP de prueba", ROL);
        agua = cupo.crearRubro("Agua", 3000, ROL);
        cupo.crearRubro("Albergue", 6000, ROL);
    }

    @Test
    void elEjemploDelDocumento() {
        assertThat(pedir(280).activa()).isTrue();
        assertThat(rubro().disponible()).isEqualTo(20 * M);

        Asignacion bloqueada = pedir(50);
        assertThat(bloqueada.activa()).isFalse();
        assertThat(bloqueada.regla()).isEqualTo("C1");
        assertThat(bloqueada.faltante()).isEqualTo(30 * M);
        assertThat(rubro().asignado()).isEqualTo(280 * M);

        cupo.comprometer(estado, 200 * M, "CDP adicional", ROL);
        assertThat(rubro().tope()).isEqualTo(360 * M);
        assertThat(pedir(50).activa()).isTrue();

        long retirable = jdbc.queryForObject("SELECT min(id) FROM compromiso", Long.class);
        cupo.comprometer(estado, 700 * M, "Reemplazo", ROL);
        cupo.retirar(retirable, "El actor retira su aporte", ROL);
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
        cupo.comprometer(ong, 10 * M, "Carta", ROL);

        Asignacion bloqueada = cupo.asignar(solicitud(ong, 15), ROL);

        assertThat(bloqueada.regla()).isEqualTo("C2");
        assertThat(bloqueada.faltante()).isEqualTo(5 * M);
    }

    @Test
    void losPorcentajesNoPasanDeCien() {
        assertThatThrownBy(() -> cupo.crearRubro("Salud", 1001, ROL))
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
        var sinActo = new SolicitudAsignacion(estado, agua, "Proveedor ficticio", "Pereira", "Agua en bloque", 1, M, " ");
        assertThatThrownBy(() -> cupo.asignar(sinActo, ROL)).isInstanceOf(IllegalArgumentException.class);
    }

    private Asignacion pedir(long millones) {
        return cupo.asignar(solicitud(estado, millones), ROL);
    }

    private SolicitudAsignacion solicitud(long actor, long millones) {
        return new SolicitudAsignacion(actor, agua, "Proveedor ficticio", "Pereira", "Agua en bloque", millones, M,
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
