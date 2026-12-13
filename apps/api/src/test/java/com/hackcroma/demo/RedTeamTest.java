package com.hackcroma.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.cupo.application.CupoService;
import com.hackcroma.demo.application.AgenteAtacante;
import com.hackcroma.demo.application.RedTeamService;
import com.hackcroma.demo.domain.GeneradorIntentos;
import com.hackcroma.demo.domain.Intento;
import com.hackcroma.demo.domain.Intento.Clase;
import com.hackcroma.demo.domain.Intento.Desenlace;
import com.hackcroma.demo.infrastructure.RedTeamProgramado;
import com.hackcroma.demo.infrastructure.web.RedTeamController;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * El agente atacante: la misma semilla da los mismos intentos y la misma clasificación; nada del simulacro llega a la
 * base real salvo el resumen y la cola; y la corrida nocturna no existe en las pruebas.
 */
@SpringBootTest
class RedTeamTest {

    private static final long SEMILLA = 20261213L;

    @Autowired
    private AgenteAtacante agente;

    @Autowired
    private RedTeamService redTeam;

    @Autowired
    private RedTeamController controller;

    @Autowired
    private CupoService cupo;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ApplicationContext contexto;

    @BeforeEach
    void emergenciaReal() {
        jdbc.execute("""
                TRUNCATE llamada, alerta, recibido, factura, asignacion, proveedor, compromiso, actor, rubro, ledger_entries,
                         redteam_propuesta, redteam_corrida
                RESTART IDENTITY CASCADE""");
        // Fase 3 de la urgencia, como hoy en la emergencia real (día 125).
        jdbc.update("UPDATE emergencia SET fecha_declaratoria = ?", com.hackcroma.shared.Movimientos.hoy().minusDays(124));
        long actor = cupo.crearActor("Entidad real", "publico", "coordinador");
        cupo.verificar(cupo.comprometer(actor, 5_000_000_000L, "CDP real", "ordenador"), "coordinador");
    }

    @Test
    void elGeneradorRepiteConLaMismaSemillaYNoDependeDeN() {
        List<Intento> cien = GeneradorIntentos.generar(SEMILLA, 100);
        assertThat(GeneradorIntentos.generar(SEMILLA, 100)).isEqualTo(cien);
        assertThat(GeneradorIntentos.generar(SEMILLA, 30)).isEqualTo(cien.subList(0, 30));
        assertThat(GeneradorIntentos.generar(SEMILLA + 1, 100)).isNotEqualTo(cien);
        assertThat(cien.stream().map(Intento::tipo).distinct().count()).as("variedad de tipos").isGreaterThanOrEqualTo(9);
        assertThat(cien.stream().map(i -> i.tipo() + "/" + i.variante()).distinct().count()).isGreaterThanOrEqualTo(25);
    }

    @Test
    void mismaSemillaMismaClasificacionYNadaSeEscapaDelSimulacro() {
        String antes = foto();
        List<Intento> intentos = GeneradorIntentos.generar(SEMILLA, 120);

        List<Desenlace> primera = correr(intentos);
        // Otro orden y otras tandas: cada intento parte del mismo escenario, así que no cambia nada.
        List<Intento> alReves = new ArrayList<>(intentos);
        java.util.Collections.reverse(alReves);
        List<Desenlace> segunda = correr(alReves);
        segunda.sort(java.util.Comparator.comparingInt(Desenlace::numero));

        assertThat(firmas(segunda)).isEqualTo(firmas(primera));
        assertThat(primera).as("ningún intento falla por culpa del agente")
                .noneMatch(d -> d.clase() == Clase.ERROR);
        assertThat(primera).extracting(Desenlace::clase).contains(Clase.FRENADO, Clase.RETENIDO);
        System.out.println(resumen(primera));

        assertThat(foto()).as("la emergencia real no cambió").isEqualTo(antes);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pg_namespace WHERE nspname LIKE 'simulacro\\_%'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SHOW search_path", String.class)).doesNotContain("simulacro");
    }

    @Test
    void laCorridaGuardaSoloElResumenYLosQuePasaron() {
        String antes = foto();
        RedTeamService.Corrida c = redTeam.correr(60, SEMILLA, "manual", "coordinador");

        assertThat(c.estado()).isEqualTo("terminada");
        assertThat(c.procesados()).isEqualTo(60);
        assertThat(c.frenados() + c.retenidos() + c.pasaron() + c.errores()).isEqualTo(60);
        assertThat(c.errores()).isZero();
        assertThat(c.semilla()).isEqualTo(SEMILLA);
        assertThat(c.porTipo()).isNotEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*)::int FROM redteam_propuesta", Integer.class)).isEqualTo(c.pasaron());
        assertThat(foto()).as("lo único nuevo en la base real es el resumen y la cola").isEqualTo(antes);

        RedTeamService.Corrida otra = redTeam.correr(60, SEMILLA, "manual", "supervisor");
        assertThat(List.of(otra.frenados(), otra.retenidos(), otra.pasaron(), otra.porRegla()))
                .isEqualTo(List.of(c.frenados(), c.retenidos(), c.pasaron(), c.porRegla()));

        RedTeamService.Vivo vivo = redTeam.vivo(otra.id(), 50);
        assertThat(vivo.enMemoria()).isTrue();
        assertThat(vivo.intentos()).hasSize(10);
    }

    @Test
    void elRevisorResuelveLaColaYLaApiPideRol() throws Exception {
        RedTeamService.Corrida c = redTeam.correr(120, SEMILLA, "manual", "coordinador");
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new ApiErrorHandler()).build();

        mvc.perform(post("/demo/redteam").param("n", "5").header("X-Rol", "ordenador")).andExpect(status().isForbidden());
        mvc.perform(post("/demo/redteam").param("n", "0").header("X-Rol", "coordinador")).andExpect(status().isBadRequest());
        mvc.perform(get("/demo/redteam")).andExpect(status().isOk())
                .andExpect(jsonPath("$.ultima.id").value(c.id()))
                .andExpect(jsonPath("$.pendientes").value(c.pasaron()));

        if (c.pasaron() > 0) {
            long id = redTeam.propuestas("pendiente").getFirst().id();
            assertThatThrownBy(() -> redTeam.resolver(id, true, "sí", "coordinador")).hasMessageContaining("supervisor");
            mvc.perform(post("/demo/redteam/propuestas/{id}/aceptar", id).header("X-Rol", "supervisor")
                            .contentType("application/json").content("{\"motivo\":\"Construir la regla U5\"}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("aceptada"));
            assertThatThrownBy(() -> redTeam.resolver(id, false, null, "supervisor")).hasMessageContaining("pendiente");
        }
    }

    @Test
    void laCorridaNocturnaEstaApagadaEnLasPruebas() {
        assertThat(contexto.getBeansOfType(RedTeamProgramado.class)).isEmpty();
    }

    private List<Desenlace> correr(List<Intento> intentos) {
        List<Desenlace> todos = new ArrayList<>();
        agente.correr(intentos, todos::addAll);
        return todos;
    }

    private static List<String> firmas(List<Desenlace> d) {
        return d.stream().map(x -> x.numero() + ":" + x.tipo() + "/" + x.variante() + "=" + x.clase() + ":" + x.regla()).toList();
    }

    private static String resumen(List<Desenlace> d) {
        Map<String, Map<String, Long>> porVariante = d.stream().collect(Collectors.groupingBy(x -> x.tipo() + "/" + x.variante(),
                TreeMap::new, Collectors.groupingBy(x -> x.clase() + ":" + x.regla(), TreeMap::new, Collectors.counting())));
        return porVariante.entrySet().stream().map(e -> e.getKey() + " -> " + e.getValue()).collect(Collectors.joining("\n"));
    }

    /** Todo lo de la emergencia real, menos el resumen y la cola del agente. */
    private String foto() {
        return jdbc.queryForList("""
                SELECT 'actor' AS t, count(*) AS n FROM actor UNION ALL SELECT 'compromiso', count(*) FROM compromiso
                UNION ALL SELECT 'rubro', count(*) FROM rubro UNION ALL SELECT 'proveedor', count(*) FROM proveedor
                UNION ALL SELECT 'asignacion', count(*) FROM asignacion UNION ALL SELECT 'factura', count(*) FROM factura
                UNION ALL SELECT 'recibido', count(*) FROM recibido UNION ALL SELECT 'alerta', count(*) FROM alerta
                UNION ALL SELECT 'llamada', count(*) FROM llamada UNION ALL SELECT 'ledger', count(*) FROM ledger_entries
                UNION ALL SELECT 'colusion', count(*) FROM comparacion_colusion
                UNION ALL SELECT 'reputacion', count(*) FROM reputacion_evento
                """).toString() + jdbc.queryForObject("SELECT row(e.*)::text FROM emergencia e WHERE id = 1", String.class);
    }
}
