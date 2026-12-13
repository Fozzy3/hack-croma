package com.hackcroma.geo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.geo.application.TresWService;
import com.hackcroma.geo.domain.TresW;
import com.hackcroma.shared.Movimientos;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.util.ReflectionTestUtils;

/** 3W: quién hace qué dónde y cuándo, y la alerta cuando dos actores compran lo mismo para el mismo municipio. */
class TresWTest extends BaseDePrueba {

    private static final String HEX = "a".repeat(64);

    @Autowired
    private TresWService tresW;

    @Autowired
    private AlertaService alertas;

    private long ong;

    @BeforeEach
    void otroActor() {
        ong = cupo.crearActor("Fundación Agua Viva", "ong", ROL);
        comprometer(ong, 100);
    }

    @Test
    void agrupaPorMunicipioQuienHaceQueCuandoConAsignacionesYEntregas() {
        long primera = asignar(proveedor, 10, M).id();                       // Entidad de prueba, Pereira, Risaralda
        comprar(ong, "Armenia, Quindío", "Tanque de 500 litros");
        entrega(ong, "agua", "66001", "Pereira", LocalDate.of(2026, 9, 1));
        entrega(ong, "agua", "66001", "Pereira", LocalDate.of(2026, 9, 3));

        TresW w = tresW.armar(null, null, null);
        assertThat(w.ventanaDias()).isEqualTo(30);
        assertThat(w.municipios()).extracting(TresW.Municipio::municipio).containsExactly("Pereira", "Armenia");

        TresW.Municipio pereira = w.municipios().getFirst();
        assertThat(pereira.departamento()).isEqualTo("Risaralda");
        assertThat(pereira.lat()).isNotNull();
        assertThat(pereira.actores()).containsExactly("Entidad de prueba", "Fundación Agua Viva");
        assertThat(pereira.valor()).isEqualTo(10 * M);
        assertThat(pereira.asignaciones()).isEqualTo(1);
        assertThat(pereira.entregas()).isEqualTo(2);
        assertThat(pereira.desde()).isEqualTo(LocalDate.of(2026, 9, 1));
        assertThat(pereira.actividades()).satisfiesExactly(
                a -> {
                    assertThat(a.quien()).isEqualTo("Entidad de prueba");
                    assertThat(a.fuente()).isEqualTo("asignacion");
                    assertThat(a.que()).isEqualTo("Agua");
                    assertThat(a.item()).isEqualTo("Agua en bloque");
                    assertThat(a.cantidad()).isEqualTo(10);
                    assertThat(a.valor()).isEqualTo(10 * M);
                    assertThat(a.desde()).isEqualTo(Movimientos.hoy());
                },
                a -> {
                    assertThat(a.quien()).isEqualTo("Fundación Agua Viva");
                    assertThat(a.fuente()).isEqualTo("entrega");
                    assertThat(a.que()).isEqualTo("agua");
                    assertThat(a.cantidad()).isEqualTo(2);
                    assertThat(a.valor()).isNull();
                    assertThat(a.hasta()).isEqualTo(LocalDate.of(2026, 9, 3));
                });
        assertThat(pereira.duplicadas()).isEmpty();
        assertThat(primera).isPositive();
    }

    @Test
    void sinSeudonimosNiPersonasEnLaRespuesta() {
        entrega(ong, "agua", "66001", "Pereira", LocalDate.of(2026, 9, 1));
        assertThat(tresW.armar(null, null, null).toString()).doesNotContain(HEX);
    }

    @Test
    void filtraPorFechasYRubro() {
        asignar(proveedor, 10, M);
        entrega(ong, "agua", "66001", "Pereira", LocalDate.of(2026, 9, 1));
        entrega(ong, "mercado", "66001", "Pereira", LocalDate.of(2026, 9, 1));

        assertThat(tresW.armar(null, null, "agua").municipios().getFirst().actividades())
                .extracting(TresW.Actividad::que).containsExactlyInAnyOrder("Agua", "agua");
        assertThat(tresW.armar(null, null, String.valueOf(agua)).rubro()).isEqualTo("Agua");
        assertThat(tresW.armar(null, null, "Albergue").municipios()).isEmpty();

        TresW septiembre = tresW.armar(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), null);
        assertThat(septiembre.municipios().getFirst().asignaciones()).as("la asignación es de hoy").isZero();
        assertThat(septiembre.municipios().getFirst().entregas()).isEqualTo(2);
        assertThat(tresW.armar(Movimientos.hoy().plusDays(1), null, null).municipios()).isEmpty();
        assertThatThrownBy(() -> tresW.armar(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 9, 1), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void dosActoresCompranLoMismoParaElMismoMunicipio() {
        long primera = asignar(proveedor, 10, M).id();
        Asignacion segunda = comprar(ong, "Pereira", "Bloques de agua");

        // La alerta: sobre la asignación más nueva, nombrando a las dos organizaciones.
        assertThat(segunda.estado()).isEqualTo("revision");
        Alerta alerta = alertas.listar().stream().filter(a -> a.estado().equals("abierta")).findFirst().orElseThrow();
        assertThat(alerta.tipo()).isEqualTo("compra_duplicada_actores");
        assertThat(alerta.asignacionId()).isEqualTo(segunda.id());
        assertThat(alerta.evidencia()).contains("Entidad de prueba", "Fundación Agua Viva", "Agua en bloque", "Bloques de agua",
                "asignación #" + primera, "Pereira", "30 días");

        // El 3W la muestra igual, con la alerta enlazada.
        TresW.Municipio pereira = tresW.armar(null, null, null).municipios().getFirst();
        assertThat(pereira.duplicadas()).singleElement().satisfies(d -> {
            assertThat(d.actorPrevio()).isEqualTo("Entidad de prueba");
            assertThat(d.asignacionPrevia()).isEqualTo(primera);
            assertThat(d.actor()).isEqualTo("Fundación Agua Viva");
            assertThat(d.asignacion()).isEqualTo(segunda.id());
            assertThat(d.rubro()).isEqualTo("Agua");
            assertThat(d.dias()).isZero();
            assertThat(d.alertaId()).isEqualTo(alerta.id());
        });

        // Otro ítem (menos de la mitad de palabras en común) u otro número no cuentan.
        assertThat(comprar(ong, "Pereira", "Tanque de 500 litros").estado()).isEqualTo("aceptada");
        assertThat(comprar(ong, "Pereira, Risaralda", "Agua en bloque de 20 litros").estado())
                .as("comparte la mitad de las palabras: cuenta").isEqualTo("revision");
    }

    @Test
    void laVentanaEsConfigurable() {
        asignar(proveedor, 10, M);
        jdbc.update("UPDATE asignacion SET creada_en = now() - interval '10 days'");
        Object servicio = AopTestUtils.getUltimateTargetObject(cupo);
        Object antes = ReflectionTestUtils.getField(servicio, "ventanaDuplicadas");
        ReflectionTestUtils.setField(servicio, "ventanaDuplicadas", 5);
        try {
            assertThat(comprar(ong, "Pereira", "Agua en bloque").estado()).as("fuera de 5 días").isEqualTo("aceptada");
        } finally {
            ReflectionTestUtils.setField(servicio, "ventanaDuplicadas", antes);
        }
        assertThat(new TresWService(jdbc, 5).armar(null, null, null).municipios().getFirst().duplicadas()).isEmpty();
        assertThat(new TresWService(jdbc, 30).armar(null, null, null).municipios().getFirst().duplicadas()).hasSize(1);
    }

    private Asignacion comprar(long actor, String municipio, String item) {
        return cupo.asignar(new SolicitudAsignacion(actor, agua, proveedor, municipio, item, "unidad", 1, M, "Convenio 1"), ROL);
    }

    /** Directo a la base: el cruce de beneficiarios ya tiene sus pruebas. El seudónimo es de mentira. */
    private void entrega(long actor, String tipo, String divipola, String municipio, LocalDate fecha) {
        long lote = jdbc.queryForObject("INSERT INTO lote_entregas (actor_id, cantidad, huella, rol) VALUES (?, 1, ?, ?) RETURNING id",
                Long.class, actor, HEX, ROL);
        jdbc.update("INSERT INTO entrega (lote_id, actor_id, tipo, divipola, municipio, fecha, beneficiario) VALUES (?, ?, ?, ?, ?, ?, ?)",
                lote, actor, tipo, divipola, municipio, fecha, HEX);
    }
}
