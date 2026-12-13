package com.hackcroma.llamadas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.DenunciaService;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.domain.Denuncia;
import com.hackcroma.llamadas.domain.Llamada;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Denuncia asistida: orientación y borrador con los datos del caso, sin datos personales de la familia. */
class DenunciaTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);

    @Autowired
    private LlamadaService llamadas;

    @Autowired
    private DenunciaService denuncias;

    @Autowired
    private FacturaService facturas;

    @BeforeEach
    void limpiar() {
        jdbc.update("DELETE FROM sorteo");
    }

    @Test
    void siNoRecibioArmaElBorradorConLosDatosDelCasoYSinDatosPersonales() {
        long factura = recibida();
        llamadas.lanzar(factura, ROL);
        long id = llamadas.entrante().orElseThrow().id();
        llamadas.responder(id, new Llamada.Reporte(null, 0L, null));

        Denuncia.Borrador b = denuncias.preparar(id);
        assertThat(b.aplica()).isTrue();
        assertThat(b.veredicto()).isEqualTo("no_recibio");
        assertThat(b.aviso()).contains("no se envía solo");

        // A quién acudir: la Personería del municipio primero, sin URL inventada; las nacionales con su sitio oficial.
        assertThat(b.entidades()).extracting(Denuncia.Entidad::codigo)
                .containsExactly("personeria", "contraloria", "procuraduria", "fiscalia");
        assertThat(b.entidades().getFirst().nombre()).isEqualTo("Personería de Pereira, Risaralda");
        assertThat(b.entidades().getFirst().url()).isNull();
        assertThat(b.entidades()).extracting(Denuncia.Entidad::url).containsExactly(null,
                "https://www.contraloria.gov.co", "https://www.procuraduria.gov.co", "https://www.fiscalia.gov.co");

        String huella = jdbc.queryForObject("SELECT hash FROM ledger_entries WHERE content LIKE ? ORDER BY id DESC LIMIT 1",
                String.class, "llamada #" + id + " |%");
        Map<String, Object> f = jdbc.queryForMap("SELECT numero, cufe FROM factura WHERE id = ?", factura);
        assertThat(b.hechos().huellaBloque()).isEqualTo(huella).hasSize(64);
        assertThat(b.hechos().cantidadFacturada()).isEqualTo(10);
        assertThat(b.hechos().cantidadEsperada()).isEqualTo(2);
        assertThat(b.hechos().cantidadReportada()).isZero();
        assertThat(b.hechos().alertaId()).as("la alerta beneficiario_no_recibio").isNotNull();
        assertThat(b.markdown()).contains("Pereira, Risaralda", "Agua en bloque", "Entidad de prueba",
                "asignación #" + b.hechos().asignacionId(), (String) f.get("numero"), (String) f.get("cufe"), huella,
                "**no recibió**", "| Cantidad facturada | 10 unidad |", "**2** unidad", "Faltan 2",
                "No se ha enviado a ninguna entidad", "www.contraloria.gov.co", "www.procuraduria.gov.co",
                "www.fiscalia.gov.co", "Personería de Pereira, Risaralda");

        // Nada que identifique a la familia: ni su código en la lista de la entidad ni la huella de su teléfono.
        List<String> familias = jdbc.queryForList("SELECT familia FROM llamada WHERE factura_id = ?", String.class, factura);
        List<String> telefonos = jdbc.queryForList(
                "SELECT telefono_hmac FROM llamada WHERE factura_id = ? AND telefono_hmac IS NOT NULL", String.class, factura);
        assertThat(familias).isNotEmpty();
        String todo = b.toString();
        familias.forEach(c -> assertThat(todo).doesNotContain(c));
        telefonos.forEach(t -> assertThat(todo).doesNotContain(t));
        assertThat(b.markdown()).contains("[Escriba su nombre").doesNotContain("Marta");
    }

    @Test
    void entregaIncompletaDiceCuantoLlegoYCuantoFalta() {
        long factura = recibida();
        llamadas.lanzar(factura, ROL);
        long id = llamadas.entrante().orElseThrow().id();
        llamadas.responder(id, new Llamada.Reporte(null, 1L, null));

        Denuncia.Borrador b = denuncias.preparar(id);
        assertThat(b.veredicto()).isEqualTo("entrega_incompleta");
        assertThat(b.markdown()).contains("entregada incompleta", "recibió **1** unidad", "Faltan 1");
    }

    @Test
    void siLaEntregaCuadraNoHayBorrador() {
        long factura = recibida();
        llamadas.lanzar(factura, ROL);
        long id = llamadas.entrante().orElseThrow().id();
        llamadas.responder(id, new Llamada.Reporte(null, 2L, null));

        Denuncia.Borrador b = denuncias.preparar(id);
        assertThat(b.aplica()).isFalse();
        assertThat(b.veredicto()).isEqualTo("confirmado");
        assertThat(b.markdown()).isNull();
        assertThat(b.hechos()).isNull();
        assertThatThrownBy(() -> denuncias.preparar(999_999)).isInstanceOf(IllegalArgumentException.class);
    }

    private long recibida() {
        long contrato = asignar(proveedor, 10, M).id();
        long id = facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-1", "%096x".formatted(1),
                DIA.plusMonths(1), 10, M, null, null), ROL).id();
        facturas.recibir(id, new SolicitudRecibido("Acueducto municipal", DIA, 10, "Remisión 1"), "supervisor");
        return id;
    }
}
