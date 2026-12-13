package com.hackcroma.llamadas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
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
import com.hackcroma.llamadas.domain.LlamadaReal;
import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.Sorteo;
import com.hackcroma.llamadas.domain.Telefonia;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** Golpe 3: nadie escoge a quién llamar y la respuesta no la manda el navegador. */
class VerificacionTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);
    private static final String TELEFONO = "+573001234567";

    @Autowired
    private SorteoService sorteos;

    @Autowired
    private LlamadaRealService reales;

    @Autowired
    private LlamadaService llamadas;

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
    void elSorteoSeComprometeAntesYCualquieraLoRecalcula() {
        List<Long> ids = List.of(registrar(1), registrar(2), registrar(3));
        Sorteo comprometido = sorteos.comprometer(ROL);
        assertThat(comprometido.semilla()).as("la semilla no sale antes de revelar").isNull();
        assertThat(comprometido.seleccion()).isEmpty();
        assertThat(comprometido.elegibles()).isEqualTo(3);
        assertThat(ledger.chain()).anySatisfy(b -> assertThat(b.content())
                .contains("sorteo #" + comprometido.id() + " comprometido", comprometido.semillaSha256()));
        assertThatThrownBy(() -> sorteos.comprometer(ROL)).as("uno pendiente a la vez")
                .isInstanceOf(IllegalArgumentException.class);

        registrar(4);   // llega después del compromiso: no entra a este sorteo
        Sorteo s = sorteos.revelar(comprometido.id(), "revisor");
        assertThat(Muestreo.sha256(s.semilla())).isEqualTo(comprometido.semillaSha256());
        List<Muestreo.Entrega> entregas = ids.stream().map(id -> new Muestreo.Entrega(id, 10 * M)).toList();
        assertThat(s.seleccion()).isEqualTo(Muestreo.seleccionar(s.semilla(),
                new Muestreo.Regla(s.montoSiempre(), s.porcentaje()), entregas));
        assertThat(s.huellaEntregas()).isEqualTo(Muestreo.huellaEntregas(entregas));
        assertThat(s.verificado()).isTrue();
        assertThat(ledger.verify().valid()).isTrue();
        assertThatThrownBy(() -> sorteos.revelar(s.id(), "revisor")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cambiarLaSemillaDespuesSeNota() {
        registrar(1);
        long id = sorteos.comprometer(ROL).id();
        sorteos.revelar(id, "revisor");
        jdbc.update("UPDATE sorteo SET semilla = ?", Muestreo.semilla());
        assertThat(sorteos.buscar(id).verificado()).isFalse();
    }

    @Test
    void laRespuestaDelTelefonoContestaLaRondaYSellaSoloElHash() {
        long factura = registrar(1);
        facturas.recibir(factura, new SolicitudRecibido("Acueducto municipal", DIA, 10, "Remisión 10"), "actor");
        llamadas.lanzar(factura, ROL);
        long enVivo = llamadas.entrante().orElseThrow().id();
        when(telefonia.llamar(eq(TELEFONO), anyMap())).thenReturn(new Telefonia.Inicio("conv_1", "CA1"));

        LlamadaReal r = reales.llamar("+57 300 123 4567", enVivo, "Marta", ROL);
        assertThat(r.telefonoFinal()).isEqualTo("67");
        assertThat(r.estado()).isEqualTo("en_curso");
        verify(telefonia).llamar(TELEFONO, Map.of("nombre", "Marta", "item", "Agua en bloque", "municipio", "Pereira, Risaralda",
                "unidad", "unidades", "atributo", "ninguno"));
        assertThatThrownBy(() -> reales.llamar(TELEFONO, enVivo, null, ROL)).as("ya está sonando")
                .isInstanceOf(IllegalArgumentException.class);

        when(telefonia.consultar("conv_1")).thenReturn(Telefonia.Resultado.enCurso());
        assertThat(reales.consultar(r.id()).estado()).isEqualTo("en_curso");
        String texto = "agente: ¿Recibió el agua?\nbeneficiario: No.\n";
        when(telefonia.consultar("conv_1")).thenReturn(new Telefonia.Resultado("terminada", "no", "analisis", texto,
                1765551600L, 42));
        LlamadaReal fin = reales.consultar(r.id());

        assertThat(fin.respuesta()).isEqualTo("no");
        assertThat(fin.transcripcionSha256()).isEqualTo(Muestreo.sha256(texto));
        assertThat(fin.duracionSeg()).isEqualTo(42);
        assertThat(llamadas.listar()).filteredOn(l -> l.id() == enVivo).singleElement()
                .satisfies(l -> assertThat(l.respuesta()).isEqualTo("no"));
        assertThat(alertas.listar()).extracting(Alerta::tipo).contains("beneficiario_no_recibio");
        List<String> bloques = ledger.chain().stream().map(Block::content).toList();
        assertThat(bloques).anySatisfy(b -> assertThat(b).contains("llamada real #" + r.id() + " terminada",
                "respuesta no", Muestreo.sha256(texto), "termina en 67"));
        assertThat(bloques).noneSatisfy(b -> assertThat(b).containsAnyOf("3001234567", "Marta", "nunca"));
        assertThat(ledger.verify().valid()).isTrue();

        reales.consultar(r.id());   // ya terminó: no vuelve a preguntar ni a sellar
        verify(telefonia, org.mockito.Mockito.times(2)).consultar("conv_1");
    }

    @Test
    void sinRespuestaClaraLaRondaSigueAbiertaYElWebhookFirmadoTambienCierra() {
        when(telefonia.llamar(eq(TELEFONO), anyMap())).thenReturn(new Telefonia.Inicio("conv_2", "CA2"));
        LlamadaReal r = reales.llamar(TELEFONO, null, null, ROL);
        when(telefonia.aviso("{}", "mala")).thenReturn(Optional.empty());
        assertThat(reales.avisar("{}", "mala")).isFalse();
        when(telefonia.aviso("{}", "buena")).thenReturn(Optional.of(new Telefonia.Aviso("conv_2",
                new Telefonia.Resultado("terminada", "sin_confirmar", "sin_dato", "agente: hola\n", null, 5))));
        assertThat(reales.avisar("{}", "buena")).isTrue();
        assertThat(reales.buscar(r.id())).satisfies(f -> {
            assertThat(f.estado()).isEqualTo("terminada");
            assertThat(f.respuesta()).isEqualTo("sin_confirmar");
        });
        assertThat(reales.avisar("{}", "buena")).as("repetido no sella otra vez").isTrue();
        assertThat(ledger.chain()).filteredOn(b -> b.content().contains("llamada real #" + r.id() + " terminada")).hasSize(1);
    }

    @Test
    void elTelefonoSeValidaYApagadaNoMarca() {
        assertThatThrownBy(() -> reales.llamar("3001234567", null, null, ROL)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> reales.llamar("+57abc", null, null, ROL)).isInstanceOf(IllegalArgumentException.class);
        verify(telefonia, never()).llamar(org.mockito.ArgumentMatchers.anyString(), anyMap());
    }

    private long registrar(int n) {
        long contrato = asignar(proveedor, 10, M).id();
        return facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-" + n, "%096x".formatted(n),
                DIA.plusDays(n), 10, M, null, null), ROL).id();
    }
}
