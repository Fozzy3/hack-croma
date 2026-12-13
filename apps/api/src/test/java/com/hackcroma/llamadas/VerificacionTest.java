package com.hackcroma.llamadas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.SolicitudFactura;
import com.hackcroma.llamadas.application.SorteoService;
import com.hackcroma.llamadas.domain.Muestreo;
import com.hackcroma.llamadas.domain.Sorteo;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Nadie escoge a quién llamar: el sorteo se compromete antes y cualquiera lo recalcula. */
class VerificacionTest extends BaseDePrueba {

    private static final LocalDate DIA = LocalDate.of(2026, 8, 20);

    @Autowired
    private SorteoService sorteos;

    @Autowired
    private FacturaService facturas;

    @Autowired
    private LedgerService ledger;

    @BeforeEach
    void limpiar() {
        jdbc.update("DELETE FROM sorteo");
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
        Sorteo s = sorteos.revelar(comprometido.id(), "supervisor");
        assertThat(Muestreo.sha256(s.semilla())).isEqualTo(comprometido.semillaSha256());
        List<Muestreo.Entrega> entregas = ids.stream().map(id -> new Muestreo.Entrega(id, 10 * M)).toList();
        assertThat(s.seleccion()).isEqualTo(Muestreo.seleccionar(s.semilla(),
                new Muestreo.Regla(s.montoSiempre(), s.porcentaje()), entregas));
        assertThat(s.huellaEntregas()).isEqualTo(Muestreo.huellaEntregas(entregas));
        assertThat(s.verificado()).isTrue();
        assertThat(ledger.verify().valid()).isTrue();
        assertThatThrownBy(() -> sorteos.revelar(s.id(), "supervisor")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cambiarLaSemillaDespuesSeNota() {
        registrar(1);
        long id = sorteos.comprometer(ROL).id();
        sorteos.revelar(id, "supervisor");
        jdbc.update("UPDATE sorteo SET semilla = ?", Muestreo.semilla());
        assertThat(sorteos.buscar(id).verificado()).isFalse();
    }

    private long registrar(int n) {
        long contrato = asignar(proveedor, 10, M).id();
        return facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-" + n, "%096x".formatted(n),
                DIA.plusDays(n), 10, M, null, null), ROL).id();
    }
}
