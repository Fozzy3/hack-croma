package com.hackcroma.facturas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.when;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.analisis.infrastructure.persistence.CobrosWarehouse;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.Rubro;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.facturas.domain.VerificadorDian;
import com.hackcroma.llamadas.application.LlamadaService;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/** R5 y las alertas de R6 que actúan antes de pagar. */
class FacturaTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);

    @Autowired
    private FacturaService facturas;

    @Autowired
    private AlertaService alertas;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private LlamadaService llamadas;

    @MockitoSpyBean
    private VerificadorDian dian;

    private long contrato;

    @BeforeEach
    void contrato() {
        contrato = asignar(proveedor, 100, M).id();
    }

    @Test
    void sinRecibidoNoSePagaYDiceQuienDebeResolverlo() {
        Factura f = registrar("F-1", 1, DIA, 40);
        assertThat(f.estado()).isEqualTo("registrada");
        assertThat(f.pendientes()).hasSize(1);
        assertThat(f.pendientes().getFirst().motivo()).contains("recibido");
        assertThat(f.pendientes().getFirst().responsable()).isEqualTo("supervisor");
        assertThatThrownBy(() -> facturas.pagar(f.id(), ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("F5"));
    }

    @Test
    void elFlujoCompletoLlegaAlCuadre() {
        Factura f = registrar("F-1", 1, DIA, 40);
        facturas.recibir(f.id(), recibido(30), "supervisor");
        assertThat(buscarFactura(f.id()).pendientes()).as("recibido parcial").hasSize(1);
        facturas.recibir(f.id(), recibido(10), "supervisor");
        llamar(f.id());
        assertThat(facturas.pagar(f.id(), ROL).estado()).isEqualTo("pagada");

        registrar("F-2", 2, DIA.plusMonths(1), 10);
        Rubro rubro = cupo.cuadre().rubros().getFirst();
        assertThat(rubro.pagado()).isEqualTo(40 * M);
        assertThat(rubro.facturado()).isEqualTo(50 * M);
        assertThat(rubro.asignado()).isEqualTo(100 * M);
        assertThat(ledger.verify().valid()).isTrue();
        assertThatThrownBy(() -> facturas.pagar(f.id(), ROL)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void quienPidioElGastoNoConfirmaElRecibido() {
        Factura f = registrar("F-1", 1, DIA, 40);
        assertThatThrownBy(() -> facturas.recibir(f.id(), recibido(40), ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("F4"));
        assertThatThrownBy(() -> facturas.recibir(f.id(), recibido(41), "supervisor")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void elMismoCufeSeRechazaYQuedaLaEvidencia() {
        registrar("F-1", 1, DIA, 40);
        Factura repetida = registrar("F-9", 1, DIA.plusMonths(2), 5);
        assertThat(repetida.estado()).isEqualTo("bloqueada");
        assertThat(repetida.regla()).isEqualTo("F1");
        assertThat(ledger.chain().getLast().content()).contains("bloqueada", "F1");
        assertThat(cupo.cuadre().rubros().getFirst().facturado()).isEqualTo(40 * M);
    }

    @Test
    void laDianSimuladaFrenaLoQueNoExisteOEstaAnulado() {
        for (String[] caso : new String[][] {{"0".repeat(96), "F6", "no_existe"}, {"f".repeat(96), "F7", "anulada"}}) {
            Factura f = registrar("F-1", caso[0]);
            assertThat(f.regla()).isEqualTo(caso[1]);
            assertThat(f.dian()).isEqualTo(caso[2]);
        }
        Factura buena = registrar("F-1", 1, DIA, 1);
        assertThat(buena.dian()).isEqualTo("valida");
        assertThat(buena.secop()).as("sin warehouse lo dice").isEqualTo("sin_consultar");
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void unEndosoOUnReclamoEnRadianBloqueanLaFactura() {
        Factura endosada = registrar("F-1", "a".repeat(92) + "e037");
        assertThat(endosada.estado()).isEqualTo("bloqueada");
        assertThat(endosada.regla()).isEqualTo("F8");
        assertThat(FacturaService.mensaje("F8")).contains("037", "otro");
        Factura reclamada = registrar("F-2", "b".repeat(92) + "e031");
        assertThat(reclamada.regla()).isEqualTo("F9");
        assertThat(jdbc.queryForObject("SELECT radian FROM verificacion_factura WHERE factura_id = ?", String.class, endosada.id()))
                .contains("037");
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void unEndosoQueLlegaDespuesFrenaElPago() {
        Factura f = registrar("F-1", 1, DIA, 40);
        facturas.recibir(f.id(), recibido(40), "supervisor");
        llamar(f.id());
        // El proveedor vendió la factura (factoring) después de registrarla.
        doReturn(new VerificadorDian.Consulta(VerificadorDian.Estado.VALIDA, Set.of("030", "037"), false))
                .when(dian).consultar(anyString(), anyString());
        assertThatThrownBy(() -> facturas.pagar(f.id(), ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("F8"));
        doReturn(VerificadorDian.Consulta.sinRespuesta()).when(dian).consultar(anyString(), anyString());
        assertThatThrownBy(() -> facturas.pagar(f.id(), ROL))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.getMessage()).contains("no respondió"));
        assertThat(buscarFactura(f.id()).estado()).isEqualTo("registrada");
    }

    @Test
    void sinRespuestaDeLaDianLaFacturaQuedaEnRevision() {
        doReturn(VerificadorDian.Consulta.sinRespuesta()).when(dian).consultar(anyString(), anyString());
        Factura f = registrar("F-1", 1, DIA, 40);
        assertThat(f.estado()).isEqualTo("registrada");
        assertThat(f.dian()).isEqualTo("sin_respuesta");
        assertThat(abiertas()).extracting(Alerta::tipo).contains("dian_sin_verificar");
    }

    @Test
    void unCufeYaCobradoEnSecopRetieneElPagoYMuestraElContrato() {
        Factura f = registrar("F-1", CobrosWarehouse.CUFE_DE_PRUEBA);
        assertThat(f.estado()).isEqualTo("registrada");
        assertThat(f.secop()).isEqualTo("cobrada");
        assertThat(abiertas()).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo("cobrada_en_secop");
            assertThat(a.evidencia()).contains("CO1.PCCNTR.0000001", "simulado");
        });
        facturas.recibir(f.id(), recibido(1), "supervisor");
        assertThatThrownBy(() -> facturas.pagar(f.id(), ROL)).isInstanceOf(ReglaIncumplida.class);
    }

    private Factura registrar(String numero, String cufe) {
        return facturas.registrar(new SolicitudFactura(contrato, "999000001", numero, cufe, DIA, 1, M, null, null), ROL);
    }

    @Test
    void noSeFacturaMasDeLoAsignado() {
        registrar("F-1", 1, DIA, 60);
        Factura otra = registrar("F-2", 2, DIA.plusMonths(1), 50);
        assertThat(otra.regla()).isEqualTo("F2");
        assertThat(otra.faltante()).isEqualTo(10 * M);
        assertThat(registrar("F-2", 2, DIA.plusMonths(1), 40).estado()).as("corregida sí entra").isEqualTo("registrada");
    }

    @Test
    void laFacturaDebeSerDelProveedorDelContrato() {
        Factura ajena = facturas.registrar(new SolicitudFactura(contrato, "999000009", "F-1", cufe(1), DIA, 1, M, null, null), ROL);
        assertThat(ajena.regla()).isEqualTo("F3");
    }

    @Test
    void unaPosibleDuplicadaRetieneElPagoHastaQueElRevisorLaLibere() {
        registrar("F-1", 1, DIA, 20);
        Factura parecida = registrar("F-2", 2, DIA.plusDays(7), 20);
        facturas.recibir(parecida.id(), recibido(20), "supervisor");
        assertThat(buscarFactura(parecida.id()).pendientes().getFirst().responsable()).contains("supervisor");
        assertThatThrownBy(() -> facturas.pagar(parecida.id(), ROL)).isInstanceOf(ReglaIncumplida.class);

        alertas.resolver(abiertas().getFirst().id(), true, "Son dos entregas con remisión distinta", "supervisor");
        llamar(parecida.id());
        assertThat(facturas.pagar(parecida.id(), ROL).estado()).isEqualTo("pagada");
        registrar("F-3", 3, DIA.plusDays(15), 20);
        assertThat(abiertas()).as("a los ocho días ya no").isEmpty();
        registrar("F-3", 4, DIA.plusMonths(3), 7);
        assertThat(abiertas()).as("mismo número").hasSize(1);
    }

    @Test
    void elMismoNumeroSeReconoceAunqueSeEscribaDistinto() {
        registrar("FE-101", 1, DIA, 20);
        registrar("fe 101", 2, DIA.plusMonths(1), 5);
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("posible_duplicada");
        registrar("FE-1010", 3, DIA.plusMonths(2), 6);
        assertThat(abiertas()).hasSize(1);
    }

    @Test
    void unaAlertaConfirmadaRechazaLaFacturaYLiberaSuValor() {
        registrar("F-1", 1, DIA, 50);
        Factura parecida = registrar("F-2", 2, DIA, 50);
        alertas.resolver(abiertas().getFirst().id(), false, "Es la misma entrega", "supervisor");
        assertThat(buscarFactura(parecida.id()).estado()).isEqualTo("rechazada");
        assertThat(registrar("F-3", 3, DIA.plusMonths(1), 50).estado()).isEqualTo("registrada");
        assertThat(registrar("F-4", 2, DIA.plusMonths(2), 1).regla()).as("su CUFE no vuelve a entrar").isEqualTo("F1");
    }

    @Test
    void unaMaquinaNoTrabajaMasDe24HorasAlDia() {
        facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-1", cufe(1), DIA, 24, M, 1, 1), ROL);
        assertThat(abiertas()).isEmpty();
        facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-2", cufe(2), DIA, 49, M, 1, 2), ROL);
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("cantidad_imposible");
    }

    @Test
    void elPrecioDeLaFacturaSeComparaConElContratoYLaReferencia() {
        facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-1", cufe(1), DIA, 1, M + 1, null, null), ROL);
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("sobreprecio");
    }

    @Test
    void unaFacturaAnteriorALaEmergenciaRetieneElPago() {
        registrar("F-1", 1, LocalDate.of(2026, 8, 10), 1);
        assertThat(abiertas()).isEmpty();
        Factura vieja = registrar("F-2", 2, LocalDate.of(2019, 1, 1), 10);
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("fecha_anterior");
        assertThat(buscarFactura(vieja.id()).nivel()).isEqualTo("rojo");
    }

    @Test
    void unContratoFacturadoNoSeAnulaHastaRechazarLaFactura() {
        Factura f = registrar("F-1", 1, LocalDate.of(2019, 1, 1), 10);
        assertThatThrownBy(() -> cupo.anular(contrato, "x", ROL)).isInstanceOf(IllegalArgumentException.class);
        alertas.resolver(abiertas().getFirst().id(), false, "No es de la emergencia", "supervisor");
        assertThat(buscarFactura(f.id()).estado()).isEqualTo("rechazada");
        cupo.anular(contrato, "El proveedor no cumple", ROL);
        assertThat(cupo.cuadre().rubros().getFirst().asignado()).isZero();
    }

    private void llamar(long factura) {
        llamadas.lanzar(factura, ROL);
        llamadas.responder(llamadas.entrante().orElseThrow().id(), "si");
    }

    private Factura registrar(String numero, int cufe, LocalDate fecha, long millones) {
        return facturas.registrar(
                new SolicitudFactura(contrato, "999000001", numero, cufe(cufe), fecha, millones, M, null, null), ROL);
    }

    private static SolicitudRecibido recibido(long cantidad) {
        return new SolicitudRecibido("Acueducto municipal", DIA, cantidad, "Remisión 10");
    }

    private static String cufe(int n) {
        return "%096x".formatted(n);
    }

    private Factura buscarFactura(long id) {
        return facturas.listar().stream().filter(f -> f.id() == id).findFirst().orElseThrow();
    }

    private List<Alerta> abiertas() {
        return alertas.listar().stream().filter(a -> a.estado().equals("abierta")).toList();
    }
}
