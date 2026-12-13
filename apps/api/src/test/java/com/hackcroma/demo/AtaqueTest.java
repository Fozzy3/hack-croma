package com.hackcroma.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.demo.application.AtaqueService;
import com.hackcroma.demo.domain.Ataque.Paso;
import com.hackcroma.demo.domain.Ataque.Resultado;
import com.hackcroma.demo.infrastructure.web.AtaqueController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Cada ataque corre de verdad, termina frenado sin girar un peso, se puede repetir y no deja rastro en la base real. */
@SpringBootTest
class AtaqueTest {

    private static final Map<Integer, String> REGLAS = Map.of(1, "F1", 2, "P1", 3, "colusion_rojo", 4, "F5", 5, "F5");

    @Autowired
    private AtaqueService ataques;

    @Autowired
    private CupoService cupo;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emergenciaReal() {
        // Algo de «datos reales» para comprobar que el simulacro no los ve ni los cambia.
        jdbc.execute("""
                TRUNCATE llamada, alerta, recibido, factura, asignacion, proveedor, compromiso, actor, rubro, ledger_entries
                RESTART IDENTITY CASCADE""");
        long actor = cupo.crearActor("Entidad real", "publico", "coordinador");
        cupo.verificar(cupo.comprometer(actor, 5_000_000_000L, "CDP real", "ordenador"), "coordinador");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5})
    void terminaFrenadoSinGirarUnPesoYSePuedeRepetir(int numero) {
        String antes = foto();

        Resultado primero = ataques.atacar(numero);
        Resultado segundo = ataques.atacar(numero);

        for (Resultado r : new Resultado[] {primero, segundo}) {
            assertThat(r.frenado()).as("ataque %d frenado: %s", numero, r.pasos()).isTrue();
            assertThat(r.pesosGirados()).isZero();
            assertThat(r.pesosEnJuego()).isPositive();
            assertThat(r.regla()).isEqualTo(REGLAS.get(numero));
            assertThat(r.llave()).isNotBlank();
            assertThat(r.mensaje()).isNotBlank();
            assertThat(r.bloque()).isNotNull();
            assertThat(r.bloque().hash()).matches("[0-9a-f]{64}");
            assertThat(r.cadenaIntegra()).isTrue();
            assertThat(r.pasos()).extracting(Paso::tipo).contains("preparacion", "ataque", "freno");
        }
        assertThat(segundo.escenario()).isNotEqualTo(primero.escenario());
        assertThat(segundo.regla()).isEqualTo(primero.regla());

        assertThat(foto()).as("la emergencia real no cambió").isEqualTo(antes);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pg_namespace WHERE nspname LIKE 'simulacro\\_%'", Integer.class))
                .as("el esquema del simulacro se borró").isZero();
        assertThat(jdbc.queryForObject("SHOW search_path", String.class)).doesNotContain("simulacro");
    }

    @Test
    void lasReglasYMensajesSonLosDeLosServicios() {
        assertThat(ataques.atacar(1).mensaje()).contains("CUFE");
        assertThat(ataques.atacar(2).mensaje()).contains("no está aprobado").contains("misma dirección");
        assertThat(ataques.atacar(3).mensaje()).contains("rojo");
        assertThat(ataques.atacar(4).mensaje()).contains("no contestaron");
        Resultado entrega = ataques.atacar(5);
        assertThat(entrega.mensaje()).contains("no recibió");
        assertThat(entrega.pasos()).anyMatch(p -> p.resultado().contains("F4"));
    }

    @Test
    void laApiListaLosCincoYRechazaUnNumeroQueNoExiste() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new AtaqueController(ataques))
                .setControllerAdvice(new ApiErrorHandler()).build();
        mvc.perform(get("/demo/ataques"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[4].fuente").value(org.hamcrest.Matchers.startsWith("https://")));
        mvc.perform(post("/demo/ataques/9")).andExpect(status().isNotFound());
        mvc.perform(post("/demo/ataques/2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.frenado").value(true))
                .andExpect(jsonPath("$.pesosGirados").value(0));
    }

    private String foto() {
        return jdbc.queryForObject("""
                SELECT concat_ws('|', (SELECT count(*) FROM actor), (SELECT count(*) FROM compromiso), (SELECT count(*) FROM rubro),
                                 (SELECT count(*) FROM proveedor), (SELECT count(*) FROM asignacion), (SELECT count(*) FROM factura),
                                 (SELECT count(*) FROM alerta), (SELECT count(*) FROM llamada),
                                 (SELECT count(*) FROM ledger_entries), (SELECT max(hash) FROM ledger_entries))""", String.class);
    }
}
