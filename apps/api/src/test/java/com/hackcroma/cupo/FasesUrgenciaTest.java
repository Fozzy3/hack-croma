package com.hackcroma.cupo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.application.FasesUrgencia;
import com.hackcroma.cupo.application.SimuladorFases;
import com.hackcroma.cupo.application.SimuladorFases.Simulacion;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.shared.Movimientos;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** La urgencia que se vence: las reglas se endurecen por fase y el simulador no deja rastro. */
class FasesUrgenciaTest extends BaseDePrueba {

    private static final String REFORZADA = ("El acueducto de Pereira sigue sin servicio en tres comunas y no hay "
            + "otro proveedor aprobado con tanques en bodega; la modalidad ordinaria tardaría al menos 45 días, "
            + "según el estudio previo del 2 de abril.");

    @Autowired
    private FasesUrgencia fases;

    @Autowired
    private SimuladorFases simulador;

    @Autowired
    private LedgerService ledger;

    @Test
    void laFaseSeCuentaDesdeLaDeclaratoriaDelSismo() {
        jdbc.update("UPDATE emergencia SET fecha_declaratoria = '2026-08-10'");
        assertThat(fases.fase(LocalDate.of(2026, 8, 12)).dia()).isEqualTo(3);
        assertThat(fases.fase(LocalDate.of(2026, 8, 12)).numero()).isEqualTo(1);
        assertThat(fases.fase(LocalDate.of(2027, 4, 10)).numero()).isEqualTo(3);
        assertThat(fases.fase(LocalDate.of(2027, 8, 10)).vigente()).isFalse();
    }

    @Test
    void elMismoContratoPasaElDia3YElMes8PideMasSinGuardarNada() {
        jdbc.update("UPDATE emergencia SET fecha_declaratoria = '2026-08-10'");
        Map<String, Long> antes = conteos();
        SolicitudAsignacion contrato = solicitud(200, null);

        Simulacion dia3 = simulador.simular(contrato, LocalDate.of(2026, 8, 12));
        assertThat(dia3.fase().numero()).isEqualTo(1);
        assertThat(dia3.estado()).isEqualTo("aceptada");

        Simulacion mes8 = simulador.simular(contrato, LocalDate.of(2027, 4, 10));
        assertThat(mes8.fase().numero()).isEqualTo(3);
        assertThat(mes8.estado()).isEqualTo("bloqueada");
        assertThat(mes8.regla()).isEqualTo("U3");
        assertThat(mes8.mensaje()).contains("Ley 1523 de 2012");

        Simulacion corta = simulador.simular(contrato.conJustificacion("Agua para albergues"), LocalDate.of(2027, 4, 10));
        assertThat(corta.estado()).isEqualTo("revision");
        assertThat(corta.alertas()).extracting(a -> a.get("tipo")).containsExactly("urgencia_sin_justificacion_reforzada");

        assertThat(simulador.simular(contrato.conJustificacion(REFORZADA), LocalDate.of(2027, 4, 10)).estado())
                .isEqualTo("aceptada");

        Simulacion grande = simulador.simular(solicitud(290, REFORZADA), LocalDate.of(2027, 4, 10));
        assertThat(grande.estado()).as("290 M caben en el rubro y en la fase 3 (300 M)").isEqualTo("aceptada");
        assertThat(conteos()).as("la simulación no guarda asignaciones, alertas ni bloques").isEqualTo(antes);

        comprometer(estado, 500);
        antes = conteos();
        Simulacion excede = simulador.simular(solicitud(350, REFORZADA), LocalDate.of(2027, 4, 10));
        assertThat(excede.regla()).isEqualTo("U2");
        assertThat(excede.faltante()).isEqualTo(50 * M);
        assertThat(simulador.simular(solicitud(350, REFORZADA), LocalDate.of(2026, 8, 12)).estado()).isEqualTo("aceptada");

        Simulacion vencida = simulador.simular(contrato.conJustificacion(REFORZADA), LocalDate.of(2027, 8, 10));
        assertThat(vencida.regla()).isEqualTo("U1");

        assertThat(conteos()).isEqualTo(antes);
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void enLaFase3UnaAsignacionRealVaAlRevisorSinJustificacionReforzada() {
        jdbc.update("UPDATE emergencia SET fecha_declaratoria = ?", Movimientos.hoy().minusDays(239));

        Asignacion sin = cupo.asignar(solicitud(50, null), "ordenador");
        assertThat(sin.regla()).isEqualTo("U3");
        Asignacion corta = cupo.asignar(solicitud(50, "Agua para albergues"), "ordenador");
        assertThat(corta.estado()).isEqualTo("revision");
        Asignacion reforzada = cupo.asignar(solicitud(50, REFORZADA), "ordenador");
        assertThat(reforzada.estado()).isEqualTo("aceptada");

        Map<String, Object> guardada = jdbc.queryForMap("SELECT fase, dia_emergencia, justificacion FROM asignacion WHERE id = ?",
                reforzada.id());
        assertThat(((Number) guardada.get("fase")).intValue()).isEqualTo(3);
        assertThat(((Number) guardada.get("dia_emergencia")).intValue()).isEqualTo(240);
        assertThat(guardada.get("justificacion")).isEqualTo(REFORZADA);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM alerta WHERE asignacion_id = ? AND tipo = ?", Long.class,
                corta.id(), "urgencia_sin_justificacion_reforzada")).isEqualTo(1);
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void unaPeticionNormalNoPuedeFecharHaciaAtras() {
        assertThatThrownBy(() -> cupo.asignar(solicitud(10, null), "ordenador", LocalDate.of(2026, 8, 12)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM asignacion", Long.class)).isZero();
        assertThat(cupo.asignar(solicitud(10, null), "ordenador", Movimientos.hoy()).estado()).isEqualTo("aceptada");
    }

    private SolicitudAsignacion solicitud(long millones, String justificacion) {
        return new SolicitudAsignacion(estado, agua, proveedor, "Pereira, Risaralda", "Agua en bloque", "unidad", millones, M,
                "Resolución de prueba 001", null, justificacion);
    }

    private Map<String, Long> conteos() {
        Map<String, Long> n = new java.util.TreeMap<>();
        for (String tabla : new String[] {"asignacion", "alerta", "ledger_entries", "compromiso"}) {
            n.put(tabla, jdbc.queryForObject("SELECT count(*) FROM " + tabla, Long.class));
        }
        return n;
    }
}
