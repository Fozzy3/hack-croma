package com.hackcroma.llamadas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaRealService;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.application.SorteoService;
import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.Sorteo;
import com.hackcroma.llamadas.domain.Telefonia;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** La llamada que verifica: pregunta hechos, los compara con la factura, pondera el sorteo y ve teléfonos repetidos. */
class LlamadaVerificaTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);
    private static final String TELEFONO = "+573001234567";

    @Autowired
    private LlamadaService llamadas;

    @Autowired
    private LlamadaRealService reales;

    @Autowired
    private SorteoService sorteos;

    @Autowired
    private FacturaService facturas;

    @Autowired
    private AlertaService alertas;

    @Autowired
    private LedgerService ledger;

    @MockitoBean
    private Telefonia telefonia;

    @BeforeEach
    void limpiar() {
        jdbc.update("DELETE FROM sorteo");
        when(telefonia.activa()).thenReturn(true);
    }

    @Test
    void preguntaCuantosLlegaronSinDecirCuantosEsperaYConfirmaSiCuadra() {
        long factura = recibida(1);
        llamadas.lanzar(factura, ROL);

        Llamada.Entrante e = llamadas.entrante().orElseThrow();
        assertThat(e.pregunta()).isEqualTo("¿Cuántas unidades de «Agua en bloque» llegaron a su hogar?");
        assertThat(e.atributoTipo()).as("unidad genérica: solo cantidad").isNull();
        assertThat(enVivo().cantidadEsperada()).as("lo esperado no sale mientras no contesten").isNull();
        // Factura de 10 entre las 5 familias de la ronda: 2 cada una. Sin señales de riesgo, las simuladas cuadran.
        assertThat(llamadas.listar()).filteredOn(Llamada::simulada).hasSize(4)
                .allSatisfy(l -> assertThat(l.veredicto()).isEqualTo("confirmado"));

        llamadas.responder(e.id(), new Llamada.Reporte(null, 2L, null));
        assertThat(enVivo()).satisfies(l -> {
            assertThat(l.respuesta()).isEqualTo("si");
            assertThat(l.veredicto()).isEqualTo("confirmado");
            assertThat(l.cantidadEsperada()).isEqualTo(2);
            assertThat(l.cantidadReportada()).isEqualTo(2);
        });
        assertThat(alertas.listar()).isEmpty();
        assertThat(facturas.pagar(factura, ROL).estado()).isEqualTo("pagada");
        assertThat(ledger.chain()).anySatisfy(b -> assertThat(b.content()).contains("reportó 2 de 2", "confirmado"));
    }

    @Test
    void siReportaMenosAlertaEntregaIncompletaConLaDiferencia() {
        long factura = recibida(1);
        jdbc.update("UPDATE factura SET cantidad = 50, total = 50 * precio_unitario WHERE id = ?", factura);
        jdbc.update("INSERT INTO recibido (factura_id, recibe, fecha, cantidad, soporte, rol) VALUES (?, 'x', ?, 40, 'r', 'actor')",
                factura, DIA);
        llamadas.lanzar(factura, ROL);
        llamadas.responder(llamadas.entrante().orElseThrow().id(), new Llamada.Reporte("si", 6L, null));

        assertThat(enVivo().respuesta()).as("la cantidad manda sobre el sí").isEqualTo("incompleto");
        Alerta a = alertas.listar().getFirst();
        assertThat(a.tipo()).isEqualTo("entrega_incompleta");
        assertThat(a.facturaId()).isEqualTo(factura);
        assertThat(a.evidencia()).contains("reporta 6 de 10", "faltan 4");
        assertThat(facturas.buscar(factura).nivel()).isEqualTo("rojo");
    }

    @Test
    void otroAtributoQueElDeLaFacturaAlerta() {
        long factura = recibida(1);
        llamadas.lanzar(factura, new LlamadaService.Atributo("marca", "Cristal"), ROL);
        Llamada.Entrante e = llamadas.entrante().orElseThrow();
        assertThat(e.pregunta()).endsWith("¿Y de qué marca eran?").doesNotContain("Cristal");
        assertThat(e.atributoTipo()).isEqualTo("marca");

        llamadas.responder(e.id(), new Llamada.Reporte(null, 2L, "Postobón"));
        assertThat(enVivo().veredicto()).isEqualTo("atributo_distinto");
        assertThat(enVivo().atributoEsperado()).isEqualTo("Cristal");
        assertThat(alertas.listar()).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo("atributo_distinto");
            assertThat(a.evidencia()).contains("Postobón", "Cristal");
        });
    }

    @Test
    void conRiesgoLaSimulacionMuestraDiscrepanciasYElTelefonoCompartido() {
        long factura = recibida(1);
        riesgoso();
        llamadas.lanzar(factura, ROL);

        List<Llamada> ronda = llamadas.listar();
        assertThat(ronda).filteredOn(Llamada::simulada).extracting(Llamada::veredicto)
                .containsExactlyInAnyOrder("confirmado", "confirmado", "entrega_incompleta", "confirmado");
        assertThat(ronda).filteredOn(l -> l.familiasMismoTelefono() == 3).hasSize(3);
        assertThat(alertas.listar()).extracting(Alerta::tipo)
                .containsExactlyInAnyOrder("entrega_incompleta", "telefono_compartido", "posible_x", "posible_x");
        assertThat(alertas.listar()).filteredOn(a -> a.tipo().equals("telefono_compartido")).singleElement()
                .satisfies(a -> assertThat(a.evidencia()).contains("3 familias").doesNotContain("3009"));
    }

    @Test
    void elMismoTelefonoEnTresFamiliasAlertaYNoSeGuardaElNumero() {
        when(telefonia.llamar(eq(TELEFONO), anyMap())).thenReturn(new Telefonia.Inicio("c1", "A"),
                new Telefonia.Inicio("c2", "B"), new Telefonia.Inicio("c3", "C"));
        for (int n = 1; n <= 3; n++) {
            long factura = recibida(n);
            llamadas.lanzar(factura, ROL);
            reales.llamar(TELEFONO, llamadas.entrante().orElseThrow().id(), null, ROL);
            if (n < 3) {
                assertThat(alertas.listar()).isEmpty();
                llamadas.responder(llamadas.entrante().orElseThrow().id(), new Llamada.Reporte(null, 2L, null));
            }
        }
        assertThat(alertas.listar()).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo("telefono_compartido");
            assertThat(a.evidencia()).contains("3 familias", "F1-5", "F2-5", "F3-5");
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM llamada WHERE telefono_hmac IS NOT NULL AND NOT simulada",
                Integer.class)).isEqualTo(3);
        String todo = jdbc.queryForObject("""
                SELECT string_agg(t::text, ' ') FROM (SELECT l::text AS t FROM llamada l UNION ALL SELECT r::text FROM llamada_real r
                UNION ALL SELECT a.evidencia FROM alerta a) x""", String.class);
        assertThat(todo).doesNotContain("3001234567");
        assertThat(ledger.chain()).extracting(Block::content).noneSatisfy(b -> assertThat(b).contains("3001234567"));
    }

    @Test
    void laRespuestaDelTelefonoRealTraeLaCantidadYSeCompara() {
        long factura = recibida(1);
        llamadas.lanzar(factura, ROL);
        long enVivo = llamadas.entrante().orElseThrow().id();
        when(telefonia.llamar(eq(TELEFONO), anyMap())).thenReturn(new Telefonia.Inicio("conv_9", "CA9"));
        reales.llamar(TELEFONO, enVivo, null, ROL);
        verify(telefonia).llamar(eq(TELEFONO), eq(Map.of("nombre", "la persona beneficiaria", "item", "Agua en bloque",
                "municipio", "Pereira, Risaralda", "unidad", "unidades", "atributo", "ninguno")));

        when(telefonia.consultar(anyString())).thenReturn(new Telefonia.Resultado("terminada", "sin_confirmar", "analisis",
                "agente: ¿cuántas?\nbeneficiario: una\n", null, 30, 1L, null));
        long real = reales.listar().getFirst().id();
        assertThat(reales.consultar(real).cantidadReportada()).isEqualTo(1);
        assertThat(enVivo()).satisfies(l -> {
            assertThat(l.respuesta()).isEqualTo("incompleto");
            assertThat(l.veredicto()).isEqualTo("entrega_incompleta");
        });
        assertThat(alertas.listar()).extracting(Alerta::tipo).containsExactly("entrega_incompleta");
    }

    @Test
    void elSorteoPonderadoCongelaLosPesosYSeVerifica() {
        long limpia = recibida(1);
        long riesgosa = recibida(2);
        riesgoso();   // todas son del mismo proveedor: las dos suben
        Sorteo c = sorteos.comprometer(ROL);
        assertThat(c.huellaPesos()).isNotNull();
        assertThat(c.entregas()).extracting(Muestreo.Entrega::peso).containsExactly(3, 3);
        assertThat(ledger.chain()).anySatisfy(b -> assertThat(b.content()).contains("pesos sha256 " + c.huellaPesos()));

        jdbc.update("DELETE FROM alerta");   // cerrar las alertas después no cambia el peso comprometido
        Sorteo s = sorteos.revelar(c.id(), "revisor");
        assertThat(s.entregas()).extracting(Muestreo.Entrega::peso).containsExactly(3, 3);
        assertThat(s.seleccion()).isEqualTo(Muestreo.seleccionar(s.semilla(), new Muestreo.Regla(s.montoSiempre(),
                s.porcentaje()), List.of(new Muestreo.Entrega(limpia, 10 * M, 3, List.of()),
                new Muestreo.Entrega(riesgosa, 10 * M, 3, List.of()))));
        assertThat(s.verificado()).isTrue();

        jdbc.update("UPDATE sorteo SET pesos = '{1,1}'");
        assertThat(sorteos.buscar(c.id()).verificado()).as("cambiar los pesos se nota").isFalse();
        jdbc.update("UPDATE sorteo SET pesos = NULL");
        assertThat(sorteos.buscar(c.id()).verificado()).as("borrarlos también").isFalse();
    }

    /** Dos alertas abiertas del proveedor: peso 3. No frenan la factura, que solo mira las suyas. */
    private void riesgoso() {
        for (int i = 0; i < 2; i++) {
            jdbc.update("INSERT INTO alerta (tipo, proveedor_id, evidencia) VALUES ('posible_x', ?, 'prueba')", proveedor);
        }
    }

    private long recibida(int n) {
        long contrato = asignar(proveedor, 10, M).id();
        long id = facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-" + n, "%096x".formatted(n),
                DIA.plusMonths(n), 10, M, null, null), ROL).id();
        facturas.recibir(id, new SolicitudRecibido("Acueducto municipal", DIA, 10, "Remisión " + n), "actor");
        return id;
    }

    private Llamada enVivo() {
        return llamadas.listar().stream().filter(l -> !l.simulada()).findFirst().orElseThrow();   // la más reciente
    }
}
