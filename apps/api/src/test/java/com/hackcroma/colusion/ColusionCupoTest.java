package com.hackcroma.colusion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.blockchain.domain.Block;
import com.hackcroma.colusion.application.ColusionService;
import com.hackcroma.colusion.domain.Cotizacion;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** La colusión como compuerta al asignar: rojo retiene, amarillo alerta, verde pasa. Empresas ficticias. */
class ColusionCupoTest extends BaseDePrueba {

    private static final String TEXTO = "Entregamos los tanques en el sitio acordado con transporte incluido y personal "
            + "propio para el descargue, garantía de doce meses por defectos de fábrica y reposición en cinco días hábiles";
    private static final String OTRO = "Nuestra oferta cubre fabricación y despacho desde la planta; el cliente recibe en "
            + "bodega, revisa cada unidad y firma la remisión, con soporte telefónico durante el primer año de uso";
    private static final Map<String, Long> PRECIOS = Map.of("Tanque", 1_000_000L, "Filtro", 120_000L, "Tubo", 35_000L);
    private static final Map<String, Long> DISTINTOS = Map.of("Tanque", 1_090_000L, "Filtro", 111_000L, "Tubo", 41_000L);

    @Autowired
    private AlertaService alertas;

    @Autowired
    private LedgerService ledger;

    @Autowired
    private ColusionService colusiones;

    @Test
    void enRojoElContratoQuedaEnRevisionConAlertaYSello() {
        Asignacion a = asignarCon(List.of(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS, null),
                cotizacion("900000002", "Calle 1 # 2-3", TEXTO, DISTINTOS, null)));

        assertThat(a.estado()).isEqualTo("revision");
        assertThat(a.activa()).isFalse();
        assertThat(rubroAsignado()).as("retenido: no usa cupo").isZero();
        Alerta alerta = abierta("colusion_rojo");
        assertThat(alerta.evidencia()).contains("rojo").contains("misma dirección").contains("texto copiado");

        ColusionService.Comparacion c = colusiones.deAsignacion(a.id()).orElseThrow();
        assertThat(c.nivel()).isEqualTo("rojo");
        assertThat(c.proveedores()).extracting(ColusionService.Empresa::razonSocial)
                .containsExactly("Empresa 900000001", "Empresa 900000002");
        assertThat(ledger.chain()).extracting(Block::content)
                .anyMatch(b -> b.startsWith("colusión #%d rojo | asignación #%d".formatted(c.id(), a.id()))
                        && b.contains(c.huella()));
        assertThat(ledger.verify().valid()).isTrue();

        alertas.resolver(alerta.id(), true, "Cotizaciones revisadas: formato de la entidad", "supervisor");
        assertThat(rubroAsignado()).as("el supervisor la libera y pasa al cupo").isEqualTo(10 * M);
    }

    @Test
    void enAmarilloSoloAlertaYElContratoPasa() {
        Asignacion a = asignarCon(List.of(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS, null),
                cotizacion("900000002", "Calle 1 # 2-3", OTRO, DISTINTOS, null)));

        assertThat(a.estado()).isEqualTo("aceptada");
        Alerta alerta = abierta("colusion_amarillo");
        assertThat(colusiones.deAsignacion(a.id()).orElseThrow().nivel()).isEqualTo("amarillo");

        alertas.resolver(alerta.id(), true, "Comparten edificio de oficinas", "supervisor");
        assertThat(rubroAsignado()).as("liberar no la cuenta dos veces").isEqualTo(10 * M);
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void enVerdePasaSinAlertasYQuedaGuardada() {
        Asignacion a = asignarCon(List.of(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS, null),
                cotizacion("900000002", "Carrera 9 # 8-7", OTRO, DISTINTOS, null)));

        assertThat(a.estado()).isEqualTo("aceptada");
        assertThat(alertas.listar()).isEmpty();
        assertThat(colusiones.deAsignacion(a.id()).orElseThrow().nivel()).isEqualTo("verde");
        assertThat(colusiones.listar()).hasSize(1);
    }

    @Test
    void elMismoRepresentanteMasLaMismaDireccionRetiene() {
        Asignacion a = asignarCon(List.of(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS, "1.020.304.050"),
                cotizacion("900000002", "Calle 1 # 2-3", OTRO, DISTINTOS, "1020304050")));

        assertThat(a.estado()).isEqualTo("revision");
        assertThat(abierta("colusion_rojo").evidencia()).contains("mismo representante").doesNotContain("1020304050");
        String guardado = jdbc.queryForObject("SELECT proveedores::text || senales::text FROM comparacion_colusion", String.class);
        assertThat(guardado).doesNotContain("1020304050").doesNotContain(Cotizacion.huellaRepresentante("1020304050"));
    }

    @Test
    void sinCotizacionesTodoSigueIgualYConDatosMalosNoSeGuardaNada() {
        assertThat(asignar(proveedor, 10, M).estado()).isEqualTo("aceptada");
        assertThat(colusiones.listar()).isEmpty();

        assertThatThrownBy(() -> asignarCon(List.of(cotizacion("900000001", "Calle 1", TEXTO, PRECIOS, null))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM asignacion", Long.class)).isEqualTo(1);
    }

    @Test
    void laComparacionSueltaSeGuardaYSeSella() {
        ColusionService.Comparacion c = colusiones.comparar(List.of(
                cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS, null),
                cotizacion("900000002", "Calle 1 # 2-3", TEXTO, DISTINTOS, null)), ROL);

        assertThat(c.asignacionId()).isNull();
        assertThat(c.nivel()).isEqualTo("rojo");
        assertThat(ledger.chain().getLast().content()).contains("sin contrato").contains(c.huella());
        assertThat(alertas.listar()).as("sin contrato no hay qué retener").isEmpty();
    }

    private Asignacion asignarCon(List<Cotizacion> cotizaciones) {
        return cupo.asignar(new SolicitudAsignacion(estado, agua, proveedor, "Pereira, Risaralda", "Agua en bloque",
                "unidad", 10, M, "Resolución de prueba 001", cotizaciones), ROL);
    }

    private Alerta abierta(String tipo) {
        return alertas.listar().stream().filter(x -> x.tipo().equals(tipo) && x.estado().equals("abierta"))
                .findFirst().orElseThrow();
    }

    private long rubroAsignado() {
        return cupo.cuadre().rubros().stream().filter(r -> r.id() == agua).findFirst().orElseThrow().asignado();
    }

    private static Cotizacion cotizacion(String nit, String direccion, String texto, Map<String, Long> precios,
                                         String representante) {
        return new Cotizacion(nit, "Empresa " + nit, direccion, texto, precios, representante);
    }
}
