package com.hackcroma.ciudadania;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.facturas.domain.SolicitudRecibido;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.domain.Llamada;
import com.hackcroma.shared.Huella;
import com.hackcroma.shared.Movimientos;
import com.jayway.jsonpath.JsonPath;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** La demo: cada visitante es una persona ficticia con su clave. */
@TestPropertySource(properties = "veeduria.token=token-de-prueba")
class CiudadaniaTest extends BaseDePrueba {

    private static final String CASO = """
            {"ruta":"%s","ayudaId":%s,"entidad":"Alcaldía de Pereira","municipio":"Pereira","hechos":"%s",
             "pide":"Que me digan cuándo llega.","urgente":false,"consentimiento":%s}""";

    @Autowired
    private WebApplicationContext contexto;
    @Autowired
    private LlamadaService llamadas;
    @Autowired
    private FacturaService facturas;
    @Autowired
    private LedgerService ledger;

    private MockMvc mvc;

    @BeforeEach
    void web() {
        jdbc.execute("TRUNCATE ciudadano RESTART IDENTITY CASCADE");
        mvc = MockMvcBuilders.webAppContextSetup(contexto).build();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder p, String clave, String cuerpo) {
        if (clave != null) {
            p.header("X-Ciudadano", clave);
        }
        return p.contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    private String leer(MockHttpServletRequestBuilder p, String campo) throws Exception {
        return String.valueOf((Object) JsonPath.read(mvc.perform(p).andExpect(status().is2xxSuccessful())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8), campo));
    }

    private String persona() throws Exception {
        return leer(post("/ciudadania/demo"), "$.clave");
    }

    private String abrir(String clave, String ruta, String ayuda) throws Exception {
        return leer(json(post("/ciudadania/casos"), clave, CASO.formatted(ruta, ayuda, "No llegó nada.", true)), "$.numero");
    }

    private void autorizar(String clave, String numero) throws Exception {
        String texto = leer(get("/ciudadania/casos/" + numero).header("X-Ciudadano", clave), "$.documento");
        mvc.perform(json(post("/ciudadania/casos/" + numero + "/autorizar"), clave, "{\"huella\":\"" + Huella.sha256(texto) + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("autorizado"));
    }

    @Test
    void nadieVeNiTocaLoDeOtraPersona() throws Exception {
        long ayuda = asignar(proveedor, 10, M).id();
        String ana = persona();
        String numero = abrir(ana, "peticion", String.valueOf(ayuda));
        asignar(proveedor, 5, M);
        asignar(proveedor, 5, M);
        String beto = persona();   // sus dos entregas son las nuevas

        mvc.perform(get("/ciudadania/yo").header("X-Ciudadano", beto)).andExpect(status().isOk())
                .andExpect(jsonPath("$.casos").isEmpty()).andExpect(jsonPath("$.ayudas.length()").value(2));
        String cuerpo = CASO.formatted("tutela", "null", "Otro texto.", true);
        Object[][] intentos = {{HttpMethod.GET, "", ""}, {HttpMethod.PUT, "", cuerpo}, {HttpMethod.POST, "/autorizar", "{\"huella\":\"x\"}"},
                {HttpMethod.POST, "/presentado", "{\"fecha\":\"2026-12-01\",\"donde\":\"x\"}"}, {HttpMethod.POST, "/respondido", "{}"},
                {HttpMethod.POST, "/cerrar", "{}"}, {HttpMethod.GET, "/documento.pdf", ""}};
        for (Object[] i : intentos) {
            String ruta = "/ciudadania/casos/" + numero + i[1];
            mvc.perform(json(MockMvcRequestBuilders.request((HttpMethod) i[0], ruta), beto, (String) i[2])).andExpect(status().isNotFound());
            mvc.perform(json(MockMvcRequestBuilders.request((HttpMethod) i[0], ruta), null, (String) i[2])).andExpect(status().isUnauthorized());
            // Un cargo no abre el caso de nadie.
            mvc.perform(json(MockMvcRequestBuilders.request((HttpMethod) i[0], ruta), null, (String) i[2]).header("X-Rol", "supervisor"))
                    .andExpect(status().isUnauthorized());
        }
        // Tampoco se abre un caso sobre la entrega de otro.
        mvc.perform(json(post("/ciudadania/casos"), beto, CASO.formatted("peticion", ayuda, "Hola.", true))).andExpect(status().isNotFound());
        mvc.perform(get("/ciudadania/casos/" + numero).header("X-Ciudadano", ana)).andExpect(jsonPath("$.hechos").value("No llegó nada."));
    }

    @Test
    void deLaLlamadaAlCasoConUnPaseDeUnSoloUso() throws Exception {
        asignar(proveedor, 10, M);
        long factura = facturas.registrar(new SolicitudFactura(jdbc.queryForObject("SELECT max(id) FROM asignacion", Long.class),
                "999000001", "FE-1", "a".repeat(96), Movimientos.hoy(), 10, M, null, null), "ordenador").id();
        facturas.recibir(factura, new SolicitudRecibido("Acueducto", Movimientos.hoy(), 10, "Remisión 1"), "supervisor");
        llamadas.lanzar(factura, "supervisor");
        String respuesta = "/llamadas/" + llamadas.entrante().orElseThrow().id() + "/respuesta";
        String pase = leer(json(post(respuesta), null, "{\"cantidad\":0}"), "$.pase");

        mvc.perform(json(post("/ciudadania/persona"), null, "{\"pase\":\"" + pase + "\"}")).andExpect(status().isNoContent());
        assertThat(llamadas.listar()).filteredOn(Llamada::pidioPersona).hasSize(1);
        String clave = leer(json(post("/ciudadania/entrar"), null, "{\"pase\":\"" + pase + "\"}"), "$.clave");
        mvc.perform(json(post("/ciudadania/entrar"), null, "{\"pase\":\"" + pase + "\"}")).andExpect(status().isNotFound());
        mvc.perform(get("/ciudadania/yo").header("X-Ciudadano", clave)).andExpect(jsonPath("$.ayudas[0].respuesta").value("no"))
                .andExpect(jsonPath("$.ayudas[0].etapa").value("recibida"));
        assertThat(jdbc.queryForObject("SELECT clave_sha256 FROM ciudadano", String.class)).isEqualTo(Huella.sha256(clave));
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void siRecibioNoHayPase() throws Exception {
        asignar(proveedor, 10, M);
        long factura = facturas.registrar(new SolicitudFactura(jdbc.queryForObject("SELECT max(id) FROM asignacion", Long.class),
                "999000001", "FE-2", "b".repeat(96), Movimientos.hoy(), 10, M, null, null), "ordenador").id();
        facturas.recibir(factura, new SolicitudRecibido("Acueducto", Movimientos.hoy(), 10, "Remisión 1"), "supervisor");
        llamadas.lanzar(factura, "supervisor");
        mvc.perform(json(post("/llamadas/" + llamadas.entrante().orElseThrow().id() + "/respuesta"), null, "{\"cantidad\":2}"))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
    }

    @Test
    void sinConsentimientoNoHayCaso() throws Exception {
        mvc.perform(json(post("/ciudadania/casos"), persona(), CASO.formatted("peticion", "null", "No llegó.", false)))
                .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM caso", Integer.class)).isZero();
    }

    @Test
    void cambiaDeRutaYHayQueAutorizarOtraVez() throws Exception {
        String clave = persona();
        String numero = abrir(clave, "peticion", "null");
        autorizar(clave, numero);
        assertThat(ledger.chain()).anySatisfy(b -> assertThat(b.content()).contains("documento ciudadano autorizado")
                .doesNotContain(numero).doesNotContain("No llegó"));

        mvc.perform(json(put("/ciudadania/casos/" + numero), clave, CASO.formatted("veeduria", "null", "Somos seis familias.", true)))
                .andExpect(jsonPath("$.estado").value("borrador")).andExpect(jsonPath("$.ruta").value("veeduria"))
                .andExpect(jsonPath("$.huella").doesNotExist());
        // Autorizar un texto distinto del que leyó no sirve.
        mvc.perform(json(post("/ciudadania/casos/" + numero + "/autorizar"), clave, "{\"huella\":\"" + "0".repeat(64) + "\"}"))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/ciudadania/casos/" + numero + "/presentado"), clave, "{\"fecha\":\"2026-12-01\",\"donde\":\"Personería\"}"))
                .andExpect(status().isConflict());
        autorizar(clave, numero);
    }

    @Test
    void unaPeticionVencidaAvisaYElPdfSeLee() throws Exception {
        String clave = persona();
        String numero = abrir(clave, "peticion", "null");
        autorizar(clave, numero);
        mvc.perform(json(post("/ciudadania/casos/" + numero + "/presentado"), clave,
                        "{\"fecha\":\"2026-09-01\",\"donde\":\"Ventanilla\",\"radicado\":\"2026-123\"}"))
                .andExpect(jsonPath("$.limite").value("2026-09-22")).andExpect(jsonPath("$.vencido").value(true));
        mvc.perform(json(put("/ciudadania/casos/" + numero), clave, CASO.formatted("tutela", "null", "Cambio.", true)))
                .andExpect(status().isConflict());
        byte[] pdf = mvc.perform(get("/ciudadania/casos/" + numero + "/documento.pdf").header("X-Ciudadano", clave))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var d = Loader.loadPDF(pdf)) {
            assertThat(new PDFTextStripper().getText(d)).contains("Derecho de petición", "No llegó nada.", "No se ha enviado", numero);
        }
        mvc.perform(json(post("/ciudadania/casos/" + numero + "/respondido"), clave, "{}")).andExpect(jsonPath("$.vencido").value(false));
        mvc.perform(json(post("/ciudadania/casos/" + numero + "/cerrar"), clave, "{}")).andExpect(jsonPath("$.estado").value("cerrado"));
    }

    @Test
    void elPdfAguantaEmojisYPalabrasEternas() throws Exception {
        String clave = persona();
        String numero = leer(json(post("/ciudadania/casos"), clave, CASO.formatted("tutela", "null", "😀 " + "a".repeat(300), true)), "$.numero");
        mvc.perform(get("/ciudadania/casos/" + numero + "/documento.pdf").header("X-Ciudadano", clave)).andExpect(status().isOk());
    }

    @Test
    void elTextoNoGuardaTelefonosNiCedulas() throws Exception {
        String numero = leer(json(post("/ciudadania/casos"), persona(),
                CASO.formatted("peticion", "null", "Soy 1088123456 y mi correo es a@b.co", true)), "$.numero");
        assertThat(jdbc.queryForObject("SELECT hechos FROM caso WHERE numero = ?", String.class, numero))
                .doesNotContain("1088123456", "a@b.co");
    }

    @Test
    void loPublicoVaAgregadoYConKAnonimato() throws Exception {
        abrir(persona(), "peticion", "null");
        mvc.perform(get("/ciudadania/resumen")).andExpect(jsonPath("$.peticion").value("<5")).andExpect(jsonPath("$.total").value("<5"));
        mvc.perform(get("/ciudadania/rutas").param("urgente", "true")).andExpect(jsonPath("$.consejo.ruta").value("tutela"))
                .andExpect(jsonPath("$.rutas.length()").value(3)).andExpect(jsonPath("$.personas[0].telefono").value("123"));
    }

    @Test
    void puedeBorrarTodoLoSuyo() throws Exception {
        String clave = persona();
        abrir(clave, "peticion", "null");
        mvc.perform(delete("/ciudadania/yo").header("X-Ciudadano", clave)).andExpect(status().isNoContent());
        mvc.perform(get("/ciudadania/yo").header("X-Ciudadano", clave)).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM caso", Integer.class)).isZero();
    }
}
