package com.hackcroma.beneficiarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.beneficiarios.application.BeneficiariosService;
import com.hackcroma.beneficiarios.application.DemoBeneficiarios;
import com.hackcroma.beneficiarios.domain.Cobertura;
import com.hackcroma.beneficiarios.domain.Entregas.Alerta;
import com.hackcroma.beneficiarios.domain.Entregas.Entrada;
import com.hackcroma.beneficiarios.domain.Entregas.Lote;
import com.hackcroma.beneficiarios.domain.Seudonimo;
import com.hackcroma.beneficiarios.infrastructure.web.BeneficiariosController;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.shared.web.ApiErrorHandler;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

class BeneficiariosTest extends BaseDePrueba {

    private static final String SAL = "sal-de-prueba";
    private static final String CEDULA = "1020304050";
    private static final LocalDate DIA = LocalDate.of(2026, 10, 1);

    @Autowired
    private BeneficiariosService servicio;

    @Autowired
    private DemoBeneficiarios demo;

    @Autowired
    private BeneficiariosController controlador;

    @Autowired
    private LedgerService ledger;

    private long ong;
    private long cooperante;

    @BeforeEach
    void actores() {
        jdbc.execute("TRUNCATE zona_ayuda RESTART IDENTITY");
        ong = cupo.crearActor("ONG de prueba", "ong", ROL);
        cooperante = cupo.crearActor("Cooperante de prueba", "cooperante", ROL);
    }

    @Test
    void laMismaAyudaDeOtroActorDentroDeLaVentanaAbreAlerta() {
        servicio.registrar(estado, List.of(mercado(CEDULA, DIA), mercado("111", DIA), mercado("222", DIA), mercado("333", DIA)), "ordenador");
        Lote segundo = servicio.registrar(ong, List.of(
                mercado(CEDULA, DIA.plusDays(30)),                       // justo en el borde: cuenta
                mercado("111", DIA.plusDays(31)),                        // un día fuera: no cuenta
                entrada("agua", "222", DIA.plusDays(1))), "ordenador");      // otra ayuda: no cuenta
        Lote mismoActor = servicio.registrar(estado, List.of(mercado("333", DIA.plusDays(2))), "ordenador");

        assertThat(segundo.alertas()).hasSize(1);
        Alerta alerta = segundo.alertas().getFirst();
        assertThat(alerta.tipo()).isEqualTo("ayuda_duplicada");
        assertThat(alerta.beneficiarios()).isEqualTo(1);
        assertThat(alerta.entregas()).isEqualTo(2);
        assertThat(alerta.tipoAyuda()).isEqualTo("mercado");
        assertThat(alerta.municipio()).isEqualTo("Pereira");
        assertThat(alerta.actores()).containsExactly("Entidad de prueba", "ONG de prueba");
        assertThat(alerta.ventanaDias()).isEqualTo(30);
        // Repetir el mismo actor no es un cruce entre actores.
        assertThat(mismoActor.alertas()).isEmpty();
        assertThat(servicio.alertas()).hasSize(1);
    }

    @Test
    void laVentanaSeMideHaciaLosDosLados() {
        servicio.registrar(ong, List.of(mercado(CEDULA, DIA.plusDays(20))), "ordenador");
        // Llega después, pero la entrega es anterior: igual se cruza.
        Lote tarde = servicio.registrar(cooperante, List.of(mercado(CEDULA, DIA)), "ordenador");
        assertThat(tarde.alertas()).hasSize(1);
        assertThat(tarde.alertas().getFirst().actores()).containsExactly("Cooperante de prueba", "ONG de prueba");
    }

    @Test
    void laCedulaEnClaroNoEntraNiQuedaEnNingunLado() {
        assertThatThrownBy(() -> servicio.registrar(estado,
                List.of(new Entrada("mercado", "66001", "Pereira", "", DIA, CEDULA)), "ordenador"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining(CEDULA);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entrega", Long.class)).isZero();

        Lote lote = servicio.registrar(estado, List.of(mercado(CEDULA, DIA)), "ordenador");
        servicio.registrar(ong, List.of(mercado("1.020.304.050", DIA)), "ordenador");   // misma cédula con puntos
        assertThat(servicio.alertas()).hasSize(1);

        String seudonimo = Seudonimo.calcular(SAL, CEDULA);
        String todo = String.join("\n", jdbc.queryForList("""
                SELECT row(e.*)::text FROM entrega e
                UNION ALL SELECT row(l.*)::text FROM lote_entregas l
                UNION ALL SELECT row(a.*)::text FROM alerta_ayuda a
                UNION ALL SELECT content FROM ledger_entries""", String.class));
        assertThat(todo).doesNotContain(CEDULA).contains(seudonimo);
        // La cadena no se puede borrar: lleva el SHA-256 del lote, nunca los seudónimos.
        String cadena = String.join("\n", jdbc.queryForList("SELECT content FROM ledger_entries", String.class));
        assertThat(cadena).doesNotContain(seudonimo).contains("sha256 " + lote.huella());
        // Las respuestas tampoco traen seudónimos.
        assertThat(servicio.entregas(null).toString() + servicio.alertas() + servicio.lotes()).doesNotContain(seudonimo);
    }

    @Test
    void laApiRechazaUnCampoCedulaYNoLoDevuelve() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controlador).setControllerAdvice(new ApiErrorHandler()).build();
        String conCedula = """
                {"actorId":%d,"entregas":[{"tipo":"mercado","divipola":"66001","municipio":"Pereira","fecha":"2026-10-01",
                 "beneficiario":"%s","cedula":"%s"}]}""".formatted(estado, Seudonimo.calcular(SAL, CEDULA), CEDULA);
        mvc.perform(post("/beneficiarios/entregas").header("X-Rol", "ordenador").contentType(MediaType.APPLICATION_JSON).content(conCedula))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString(CEDULA))));
        String enClaro = """
                {"actorId":%d,"entregas":[{"tipo":"mercado","divipola":"66001","municipio":"Pereira","fecha":"2026-10-01",
                 "beneficiario":"%s"}]}""".formatted(estado, CEDULA);
        mvc.perform(post("/beneficiarios/entregas").header("X-Rol", "ordenador").contentType(MediaType.APPLICATION_JSON).content(enClaro))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", containsString("seudonimizado")))
                .andExpect(content().string(not(containsString(CEDULA))));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM entrega", Long.class)).isZero();
    }

    @Test
    void elRevisorNoRegistraEntregas() {
        assertThatThrownBy(() -> servicio.registrar(estado, List.of(mercado(CEDULA, DIA)), "supervisor"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void laCoberturaMarcaAyudaDeMasDeMenosYSinAyuda() {
        Map<String, Object> carga = demo.cargar(ROL);
        assertThat(carga).containsEntry("sintetica", true).containsEntry("alertas", 2);

        Map<String, Cobertura> mercado = porZona(servicio.cobertura("mercado", null));
        assertThat(mercado.get("Vereda La Florida")).satisfies(z -> {
            assertThat(z.estado()).isEqualTo("de_mas");
            assertThat(z.indice()).isEqualTo(1.6);
            assertThat(z.entregas()).isEqualTo(48);
            assertThat(z.atendidos()).isEqualTo(30);
            assertThat(z.duplicados()).isEqualTo(12);
            assertThat(z.sintetica()).isTrue();
        });
        assertThat(mercado.get("Vereda Altagracia").estado()).isEqualTo("de_menos");
        assertThat(mercado.get("Vereda Altagracia").indice()).isEqualTo(0.6);
        assertThat(mercado.get("Vereda La Fría").estado()).isEqualTo("sin_ayuda");
        assertThat(mercado.get("Vereda El Estanquillo").estado()).isEqualTo("equilibrada");
        // 45 días entre el cooperante y la ONG en Termales: fuera de la ventana de 30.
        assertThat(mercado.get("Vereda Termales").duplicados()).isZero();
        assertThat(porZona(servicio.cobertura("mercado", 60)).get("Vereda Termales").duplicados()).isEqualTo(4);

        // Todas las ayudas juntas: el kit de El Estanquillo suma.
        assertThat(porZona(servicio.cobertura(null, null)).get("Vereda El Estanquillo").estado()).isEqualTo("de_mas");

        assertThatThrownBy(() -> demo.cargar(ROL)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lasZonasSinDatoDeAfectadosAparecenSinIndice() {
        servicio.registrar(estado, List.of(new Entrada("techo", "66682", "Santa Rosa de Cabal", "Vereda X", DIA,
                Seudonimo.calcular(SAL, CEDULA))), "ordenador");
        Cobertura sinDato = servicio.cobertura(null, null).getFirst();
        assertThat(sinDato.hogares()).isNull();
        assertThat(sinDato.indice()).isNull();
        assertThat(sinDato.estado()).isEqualTo("sin_dato");
    }

    @Test
    void cadaLoteQuedaSelladoYSeNotaSiAlguienLoAltera() {
        Lote lote = servicio.registrar(estado, List.of(mercado(CEDULA, DIA), mercado("111", DIA)), "ordenador");
        assertThat(servicio.lotes()).singleElement().satisfies(l -> {
            assertThat(l.integro()).isTrue();
            assertThat(l.sellado()).isTrue();
            assertThat(l.huella()).isEqualTo(lote.huella());
        });
        assertThat(ledger.verify().valid()).isTrue();

        jdbc.update("UPDATE entrega SET tipo = 'kit' WHERE lote_id = ? AND id = (SELECT min(id) FROM entrega)", lote.id());
        assertThat(servicio.lotes().getFirst().integro()).isFalse();
    }

    @Test
    void elIndiceSeClasificaConUmbrales() {
        assertThat(Cobertura.clasificar(0, 10)).isEqualTo("sin_ayuda");
        assertThat(Cobertura.clasificar(7, 10)).isEqualTo("de_menos");
        assertThat(Cobertura.clasificar(8, 10)).isEqualTo("equilibrada");
        assertThat(Cobertura.clasificar(12, 10)).isEqualTo("equilibrada");
        assertThat(Cobertura.clasificar(13, 10)).isEqualTo("de_mas");
        assertThat(Cobertura.clasificar(5, null)).isEqualTo("sin_dato");
        assertThat(Cobertura.clasificar(5, 0)).isEqualTo("sin_dato");
    }

    @Test
    void elSeudonimoEsElMismoQueCalculaLaWeb() {
        // Vector fijo: seudonimo.test.mjs del front comprueba el mismo valor con crypto.subtle.
        assertThat(Seudonimo.calcular("sal-de-prueba", "CC 1.020.304.050"))
                .isEqualTo(Seudonimo.calcular("sal-de-prueba", "1020304050"))
                .isEqualTo(VECTOR);
    }

    static final String VECTOR = "13c8429bdc66cf03732da5984152ebb6e34c031bc6e0d42dd13ed9c1ae138e03";

    private static Map<String, Cobertura> porZona(List<Cobertura> lista) {
        return lista.stream().collect(Collectors.toMap(Cobertura::zona, Function.identity()));
    }

    private static Entrada mercado(String cedula, LocalDate fecha) {
        return entrada("mercado", cedula, fecha);
    }

    private static Entrada entrada(String tipo, String cedula, LocalDate fecha) {
        return new Entrada(tipo, "66001", "Pereira", "", fecha, Seudonimo.calcular(SAL, cedula));
    }
}
