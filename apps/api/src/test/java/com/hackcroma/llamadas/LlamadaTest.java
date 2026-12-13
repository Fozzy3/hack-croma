package com.hackcroma.llamadas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.domain.Llamada;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Antes de pagar se le pregunta a quien debía recibir. */
class LlamadaTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);

    @Autowired
    private LlamadaService llamadas;

    @Autowired
    private FacturaService facturas;

    @Autowired
    private AlertaService alertas;

    @Autowired
    private LedgerService ledger;

    private long factura;

    @BeforeEach
    void facturaRecibida() {
        factura = registrar(1);
        facturas.recibir(factura, new SolicitudRecibido("Acueducto municipal", DIA, 10, "Remisión 10"), "supervisor");
    }

    @Test
    void sinLlamarNoSePaga() {
        Factura f = facturas.buscar(factura);
        assertThat(f.nivel()).isEqualTo("amarillo");
        assertThat(f.pendientes()).singleElement().satisfies(p -> {
            assertThat(p.motivo()).contains("llamar a los beneficiarios");
            assertThat(p.responsable()).isEqualTo("supervisor");
        });
        assertThatThrownBy(() -> facturas.pagar(factura, ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("F5"));
    }

    @Test
    void siNadieContestaDecideElRevisor() {
        assertThatThrownBy(() -> llamadas.cerrar(factura, ROL)).isInstanceOf(IllegalArgumentException.class);
        llamadas.lanzar(factura, ROL);
        long id = enVivo();
        llamadas.cerrar(factura, ROL);

        assertThat(llamadas.entrante()).isEmpty();
        Alerta alerta = alertas.listar().getFirst();
        assertThat(alerta.tipo()).isEqualTo("sin_respuesta");
        assertThatThrownBy(() -> facturas.pagar(factura, ROL)).isInstanceOf(ReglaIncumplida.class);
        assertThatThrownBy(() -> llamadas.responder(id, "si")).isInstanceOf(IllegalArgumentException.class);

        alertas.resolver(alerta.id(), true, "Se verificó la entrega en sitio", "supervisor");
        assertThat(facturas.pagar(factura, ROL).estado()).isEqualTo("pagada");
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void mientrasNoContestenElPagoEspera() {
        llamadas.lanzar(factura, ROL);

        Factura f = facturas.buscar(factura);
        assertThat(f.nivel()).isEqualTo("amarillo");
        assertThat(f.pendientes().getFirst().motivo()).contains("1 beneficiario");
        assertThatThrownBy(() -> facturas.pagar(factura, ROL)).isInstanceOf(ReglaIncumplida.class);
    }

    @Test
    void unaRondaTieneCuatroSimuladasYUnaEnVivo() {
        llamadas.lanzar(factura, ROL);
        assertThat(llamadas.listar()).hasSize(5).filteredOn(l -> !l.simulada()).hasSize(1)
                .first().extracting(Llamada::respuesta).isNull();
        assertThat(llamadas.entrante()).hasValueSatisfying(e -> {
            assertThat(e.id()).isEqualTo(enVivo());
            assertThat(e.item()).isEqualTo("Agua en bloque");
            assertThat(e.municipio()).isEqualTo("Pereira, Risaralda");
            assertThat(e.agente()).as("ElevenLabs solo con la bandera").isEmpty();
        });
    }

    @Test
    void sePuedeContestarLaDeUnaFactura() {
        long otra = registrar(2);
        facturas.recibir(otra, new SolicitudRecibido("Acueducto municipal", DIA, 10, "Remisión 11"), "supervisor");
        assertThat(llamadas.entrante(otra)).isEmpty();
        llamadas.lanzar(factura, ROL);
        llamadas.lanzar(otra, ROL);

        long primera = llamadas.entrante().orElseThrow().id();
        assertThat(llamadas.entrante(factura).orElseThrow().id()).isEqualTo(primera);
        assertThat(llamadas.entrante(otra).orElseThrow().id()).isNotEqualTo(primera);
    }

    @Test
    void siConfirmaQueRecibioSePuedePagar() {
        llamadas.lanzar(factura, ROL);
        llamadas.responder(enVivo(), "si");
        assertThat(llamadas.entrante()).isEmpty();
        assertThat(facturas.pagar(factura, ROL).estado()).isEqualTo("pagada");
    }

    @Test
    void siDiceQueNoSeRetieneYDecideElRevisor() {
        llamadas.lanzar(factura, ROL);
        llamadas.responder(enVivo(), "no");

        assertThat(facturas.buscar(factura).nivel()).isEqualTo("rojo");
        Alerta alerta = alertas.listar().getFirst();
        assertThat(alerta.tipo()).isEqualTo("beneficiario_no_recibio");
        assertThat(alerta.facturaId()).isEqualTo(factura);
        assertThatThrownBy(() -> facturas.pagar(factura, ROL)).isInstanceOf(ReglaIncumplida.class);

        alertas.resolver(alerta.id(), true, "Recibió el hogar vecino; se verificó en sitio", "supervisor");
        assertThat(facturas.pagar(factura, ROL).estado()).isEqualTo("pagada");
    }

    @Test
    void recibirMenosTambienAlertaYNoSaberNo() {
        llamadas.lanzar(factura, ROL);
        llamadas.responder(enVivo(), "no_sabe");
        assertThat(alertas.listar()).isEmpty();

        long otra = registrar(2);
        facturas.recibir(otra, new SolicitudRecibido("Acueducto municipal", DIA, 10, "Remisión 11"), "supervisor");
        llamadas.lanzar(otra, ROL);
        llamadas.responder(llamadas.entrante().orElseThrow().id(), "incompleto");
        assertThat(alertas.listar()).extracting(Alerta::facturaId).containsExactly(otra);
    }

    @Test
    void soloSeLlamaUnaVezYConTodoLoDemasEnRegla() {
        long sinRecibido = registrar(2);
        assertThatThrownBy(() -> llamadas.lanzar(sinRecibido, ROL)).isInstanceOf(IllegalArgumentException.class);
        llamadas.lanzar(factura, ROL);
        llamadas.responder(enVivo(), "si");
        assertThatThrownBy(() -> llamadas.lanzar(factura, ROL)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void unaRespuestaNoSeCambiaNiSeInventa() {
        llamadas.lanzar(factura, ROL);
        long id = enVivo();
        assertThatThrownBy(() -> llamadas.responder(id, "no_contesta")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> llamadas.responder(id, "tal vez")).isInstanceOf(IllegalArgumentException.class);
        llamadas.responder(id, "no");
        assertThatThrownBy(() -> llamadas.responder(id, "si")).isInstanceOf(IllegalArgumentException.class);
        assertThat(alertas.listar()).hasSize(1);
    }

    @Test
    void laRespuestaQuedaEnLaAuditoriaYAlterarlaSeNota() {
        llamadas.lanzar(factura, ROL);
        llamadas.responder(enVivo(), "no");
        assertThat(ledger.chain()).anySatisfy(b -> assertThat(b.content()).contains("llamada", "respuesta no"));
        assertThat(ledger.verify().valid()).isTrue();
        jdbc.update("UPDATE llamada SET respuesta = 'si' WHERE NOT simulada");
        assertThat(ledger.verify().valid()).isFalse();
    }

    private long registrar(int n) {
        long contrato = asignar(proveedor, 10, M).id();
        return facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-" + n, "%096x".formatted(n),
                DIA.plusMonths(n), 10, M, null, null), ROL).id();
    }

    private long enVivo() {
        return llamadas.listar().stream().filter(l -> !l.simulada()).map(Llamada::id).toList().getFirst();
    }
}
