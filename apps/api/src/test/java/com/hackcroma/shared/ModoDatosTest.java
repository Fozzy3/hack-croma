package com.hackcroma.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.analisis.application.AnalisisService;
import com.hackcroma.analisis.infrastructure.persistence.AnalisisDb;
import com.hackcroma.beneficiarios.application.BeneficiariosService;
import com.hackcroma.beneficiarios.application.DemoBeneficiarios;
import com.hackcroma.beneficiarios.infrastructure.web.BeneficiariosController;
import com.hackcroma.colusion.application.ColusionService;
import com.hackcroma.colusion.infrastructure.web.ColusionController;
import com.hackcroma.llamadas.application.LlamadaService;
import com.hackcroma.llamadas.infrastructure.web.LlamadaController;
import com.hackcroma.proveedores.infrastructure.web.ProveedorController;
import com.hackcroma.shared.modo.ModoController;
import com.hackcroma.shared.modo.ModoDatos;
import com.hackcroma.shared.web.ApiErrorHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

/** Con MODO_DATOS=real no entra nada inventado; con demo (el valor por defecto) todo sigue igual. */
class ModoDatosTest extends BaseDePrueba {

    private static final String EMPRESA_FICTICIA = """
            {"nit":"999000077","razonSocial":"Ficticia S.A.S.","fechaCreacion":"2015-01-01","ciiu":"3600",
             "direccion":"Calle 9","contratosPrevios":4,"beneficiarios":true,"antecedentes":false}""";

    @Autowired
    private WebApplicationContext contexto;

    @Autowired
    private BeneficiariosService beneficiarios;

    @Autowired
    private DemoBeneficiarios demo;

    @Autowired
    private LlamadaService llamadas;

    @Autowired
    private ColusionService colusion;

    @Autowired
    private ObjectMapper json;

    @BeforeEach
    void sinEntregas() {
        jdbc.execute("TRUNCATE zona_ayuda RESTART IDENTITY");
        jdbc.execute("TRUNCATE lote_entregas RESTART IDENTITY CASCADE");
    }

    private MockMvc mvc(ModoDatos modo) {
        return MockMvcBuilders.standaloneSetup(
                        new BeneficiariosController(beneficiarios, demo, json, modo),
                        new LlamadaController(llamadas, modo),
                        new ProveedorController(proveedores, modo),
                        new ColusionController(colusion, modo),
                        new ModoController(modo, new com.hackcroma.shared.modo.SoloLectura(modo, ""), new StaticListableBeanFactory().getBeanProvider(AnalisisDb.class),
                                new StaticListableBeanFactory().getBeanProvider(AnalisisService.class)))
                .setControllerAdvice(new ApiErrorHandler()).build();
    }

    @Test
    void porDefectoEsDemo() throws Exception {
        assertThat(contexto.getBean(ModoDatos.class).modo()).isEqualTo("demo");
        MockMvcBuilders.webAppContextSetup(contexto).build().perform(get("/modo"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.modo").value("demo"))
                .andExpect(jsonPath("$.fuente").value("Datos ficticios"));
    }

    @Test
    void soloRealODemo() {
        assertThat(new ModoDatos(" REAL ").real()).isTrue();
        assertThat(new ModoDatos("").modo()).isEqualTo("demo");
        assertThatThrownBy(() -> new ModoDatos("mixto")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void enRealSeRechazaLoInventado() throws Exception {
        MockMvc mvc = mvc(new ModoDatos("real"));
        mvc.perform(get("/modo")).andExpect(status().isOk()).andExpect(jsonPath("$.modo").value("real"))
                .andExpect(jsonPath("$.fuente").value("SECOP II y RUES (datos abiertos)"));
        mvc.perform(post("/beneficiarios/demo").header("X-Rol", "coordinador"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("solo_en_demo"));
        mvc.perform(post("/facturas/1/llamadas").header("X-Rol", "supervisor"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("solo_en_demo"));
        mvc.perform(post("/proveedores").header("X-Rol", "ordenador").contentType(MediaType.APPLICATION_JSON).content(EMPRESA_FICTICIA))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("solo_en_demo"));
        mvc.perform(post("/analisis/colusion").header("X-Rol", "ordenador").contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"nit\":\"999000001\",\"razonSocial\":\"A\"},{\"nit\":\"900123456\",\"razonSocial\":\"B\"}]"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.codigo").value("solo_en_demo"));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM lote_entregas", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM proveedor WHERE nit = '999000077'", Long.class)).isZero();
        // Una empresa con NIT real sí se inscribe.
        mvc.perform(post("/proveedores").header("X-Rol", "ordenador").contentType(MediaType.APPLICATION_JSON)
                        .content(EMPRESA_FICTICIA.replace("999000077", "900123456")))
                .andExpect(status().isCreated());
    }

    @Test
    void enDemoTodoSigueIgual() throws Exception {
        MockMvc mvc = mvc(new ModoDatos("demo"));
        mvc.perform(post("/beneficiarios/demo").header("X-Rol", "coordinador")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.sintetica").value(true));
        mvc.perform(post("/proveedores").header("X-Rol", "ordenador").contentType(MediaType.APPLICATION_JSON).content(EMPRESA_FICTICIA))
                .andExpect(status().isCreated());
        // La llamada llega al servicio: la factura 1 no existe, así que es otro error, no solo_en_demo.
        mvc.perform(post("/facturas/1/llamadas").header("X-Rol", "supervisor"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("datos_invalidos"));
    }
}
