package com.hackcroma.alertas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.application.ExpedienteService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.analisis.infrastructure.persistence.CobrosWarehouse;
import com.hackcroma.colusion.domain.Cotizacion;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.Factura;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** El expediente para la Contraloría: completo, sin datos personales y con un hash que se puede recalcular. */
class ExpedienteTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);
    private static final String CEDULA = "1020304050";
    private static final String CELULAR = "3001234567";
    private static final String CORREO = "funcionaria.revisora@entidad.gov.co";
    /** Diez dígitos sueltos que empiezan como cédula o celular, fuera de un hash o un CUFE. */
    private static final Pattern PARECE_PERSONA = Pattern.compile("(?<![0-9A-Za-z])[13]\\d{9}(?![0-9A-Za-z])");

    private static final String TEXTO = "Entregamos los tanques en el sitio acordado con transporte incluido y personal "
            + "propio para el descargue, garantía de doce meses por defectos de fábrica y reposición en cinco días hábiles";
    private static final String OTRO = "Nuestra oferta cubre fabricación y despacho desde la planta; el cliente recibe en "
            + "bodega, revisa cada unidad y firma la remisión, con soporte telefónico durante el primer año de uso";
    private static final Map<String, Long> PRECIOS = Map.of("Tanque", 1_000_000L, "Filtro", 120_000L, "Tubo", 35_000L);
    private static final Map<String, Long> DISTINTOS = Map.of("Tanque", 1_090_000L, "Filtro", 111_000L, "Tubo", 41_000L);

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private FacturaService facturas;

    @Autowired
    private AlertaService alertas;

    @Autowired
    private LlamadaService llamadas;

    @Autowired
    private ExpedienteService expedientes;

    private final JsonMapper json = JsonMapper.builder().build();
    private MockMvc mvc;

    @BeforeEach
    void mvc() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
    }

    @Test
    @SuppressWarnings("unchecked")
    void unCufeYaCobradoLlevaFacturaIntentosLlamadasYCadena() throws Exception {
        long contrato = asignar(proveedor, 100, M).id();
        Factura f = facturar(contrato, "F-1", CobrosWarehouse.CUFE_DE_PRUEBA, 10);
        Factura repetida = facturar(contrato, "F-9", CobrosWarehouse.CUFE_DE_PRUEBA, 2);
        assertThat(repetida.regla()).isEqualTo("F1");
        Alerta alerta = alertas.listar().stream().filter(a -> a.tipo().equals("cobrada_en_secop")).findFirst().orElseThrow();
        // La decisión llega por HTTP con el correo de la sesión, y la justificación trae datos personales a propósito.
        mvc.perform(post("/alertas/%d/liberar".formatted(alerta.id())).header("X-Rol", "supervisor").header("Remote-User", CORREO)
                .contentType("application/json").content("""
                        {"motivo":"justificado","justificacion":"Hablé con la señora de C.C. %s al celular %s: es otro contrato"}"""
                        .formatted(CEDULA, CELULAR))).andExpect(status().isNoContent());
        facturas.recibir(f.id(), new SolicitudRecibido("Persona que recibe", DIA, 10, "Acta 1"), "supervisor");
        llamadas.lanzar(f.id(), ROL);
        llamadas.responder(llamadas.entrante().orElseThrow().id(), "si");

        String texto = exportar(alerta.id());
        Map<String, Object> e = json.readValue(texto, new TypeReference<>() { });
        Map<String, Object> c = (Map<String, Object>) e.get("contenido");

        Map<String, Object> hechos = (Map<String, Object>) c.get("hechos");
        assertThat(((Map<String, Object>) hechos.get("regla")).get("codigo")).isEqualTo("cobrada_en_secop");
        assertThat(((Map<String, Object>) hechos.get("decision")).get("motivo")).isEqualTo("justificado");
        Map<String, Object> factura = (Map<String, Object>) ((Map<String, Object>) c.get("evidencia")).get("factura");
        assertThat(factura.get("cufe")).isEqualTo(CobrosWarehouse.CUFE_DE_PRUEBA);
        assertThat((List<Map<String, Object>>) factura.get("mismoCufe")).singleElement()
                .satisfies(m -> assertThat(m.get("regla")).isEqualTo("F1"));
        assertThat((List<?>) ((Map<String, Object>) c.get("evidencia")).get("llamadas")).isNotEmpty();
        assertThat(((Map<String, Object>) ((Map<String, Object>) c.get("partes")).get("proveedor")).get("nit")).isEqualTo("999000001");

        Map<String, Object> custodia = (Map<String, Object>) c.get("cadenaDeCustodia");
        List<Map<String, Object>> bloques = (List<Map<String, Object>>) custodia.get("bloques");
        assertThat(bloques).isNotEmpty().allSatisfy(b -> assertThat(b.get("hashRecalculadoCoincide")).isEqualTo(true));
        assertThat(bloques).anySatisfy(b -> assertThat(b.get("contenido").toString()).contains("alerta #" + alerta.id() + " liberada"));
        assertThat(bloques).anySatisfy(b -> assertThat(b.get("contenidoTapado")).isEqualTo(true));
        assertThat(((Map<String, Object>) custodia.get("verificacionCadenaCompleta")).get("valida")).isEqualTo(true);
        assertThat(custodia.get("selloExterno")).isEqualTo("sin sello externo");
        assertThat((List<Map<String, Object>>) c.get("normativa")).anySatisfy(n -> {
            assertThat(n.get("norma").toString()).contains("Resolución 0075 de 2026");
            assertThat(n.get("estado").toString()).startsWith("por verificar");
        });

        sinDatosPersonales(texto);
        assertThat(texto).doesNotContain(CORREO, "Persona que recibe");
        assertThat(mvc.perform(get("/ledger")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8))
                .contains("| quien persona:").doesNotContain(CORREO);
        hashEstable(alerta.id(), e);

        String md = mvc.perform(get("/alertas/%d/expediente.md".formatted(alerta.id())).header("X-Rol", "coordinador"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(md).contains("# Expediente para la Contraloría", ((Map<String, Object>) e.get("integridad")).get("sha256").toString(),
                "Cómo verificar", "sin sello externo", "por verificar");
        sinDatosPersonales(md);
        assertThat(md).doesNotContain(CORREO);
    }

    @Test
    @SuppressWarnings("unchecked")
    void unaColusionLlevaLasCotizacionesSinElDocumentoDelRepresentante() throws Exception {
        cupo.asignar(new SolicitudAsignacion(estado, agua, proveedor, "Pereira, Risaralda", "Agua en bloque", "unidad", 10, M,
                "Resolución de prueba 001", List.of(
                        new Cotizacion("900000001", "Empresa 900000001", "Calle 1 # 2-3", TEXTO, PRECIOS, "1.020.304.050"),
                        new Cotizacion("900000002", "Empresa 900000002", "Calle 1 # 2-3", OTRO, DISTINTOS, CEDULA))), ROL);
        Alerta alerta = alertas.listar().stream().filter(a -> a.tipo().equals("colusion_rojo")).findFirst().orElseThrow();

        String texto = exportar(alerta.id());
        Map<String, Object> e = json.readValue(texto, new TypeReference<>() { });
        Map<String, Object> c = (Map<String, Object>) e.get("contenido");
        List<Map<String, Object>> cotizaciones = (List<Map<String, Object>>) ((Map<String, Object>) c.get("evidencia")).get("cotizaciones");
        assertThat(cotizaciones).singleElement().satisfies(x -> {
            assertThat(x.get("nivel")).isEqualTo("rojo");
            assertThat(x.get("selladaEnBloque")).isNotNull();
            assertThat((List<?>) x.get("senales")).isNotEmpty();
        });
        assertThat((List<Map<String, Object>>) ((Map<String, Object>) c.get("partes")).get("otrasEmpresasQueCotizaron"))
                .extracting(m -> m.get("nit")).contains("900000001", "900000002");
        assertThat(((Map<String, Object>) ((Map<String, Object>) c.get("hechos")).get("montos")).get("valorContrato")).isEqualTo(10_000_000);
        assertThat(((Map<String, Object>) c.get("hechos")).get("decision")).as("sigue abierta").isNull();
        assertThat(texto).doesNotContain("1.020.304.050");
        sinDatosPersonales(texto);
        hashEstable(alerta.id(), e);
    }

    @Test
    void soloElRevisorOElCoordinadorLoExportan() throws Exception {
        asignar(proveedor, 1, 2 * M);   // sobreprecio: abre una alerta
        long id = alertas.listar().getFirst().id();
        mvc.perform(get("/alertas/%d/expediente.json".formatted(id)).header("X-Rol", "ordenador")).andExpect(status().isForbidden());
        mvc.perform(get("/alertas/%d/expediente.json".formatted(id))).andExpect(status().isForbidden());
        mvc.perform(get("/alertas/999999/expediente.json").header("X-Rol", "supervisor")).andExpect(status().isNotFound());
    }

    private String exportar(long id) throws Exception {
        return mvc.perform(get("/alertas/%d/expediente.json".formatted(id)).header("X-Rol", "supervisor"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** El hash se recalcula desde el JSON descargado y no cambia entre dos exportaciones. */
    @SuppressWarnings("unchecked")
    private void hashEstable(long id, Map<String, Object> e) throws Exception {
        String sha = ((Map<String, Object>) e.get("integridad")).get("sha256").toString();
        String recalculado = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(expedientes.canonico(e.get("contenido")).getBytes(StandardCharsets.UTF_8)));
        assertThat(recalculado).isEqualTo(sha);
        Map<String, Object> otra = json.readValue(exportar(id), new TypeReference<>() { });
        assertThat(((Map<String, Object>) otra.get("integridad")).get("sha256")).isEqualTo(sha);
    }

    private static void sinDatosPersonales(String texto) {
        assertThat(texto).doesNotContain(CEDULA, CELULAR);
        assertThat(PARECE_PERSONA.matcher(texto).results().map(r -> r.group()).toList()).as("números que parecen cédula o celular").isEmpty();
    }

    private Factura facturar(long contrato, String numero, String cufe, long millones) {
        return facturas.registrar(new SolicitudFactura(contrato, "999000001", numero, cufe, DIA, millones, M, null, null), ROL);
    }
}
