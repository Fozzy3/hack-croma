package com.hackcroma.cupo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.cupo.application.CuadreHistorico;
import com.hackcroma.cupo.domain.Cuadre;
import com.hackcroma.facturas.application.FacturaService;
import com.hackcroma.facturas.domain.SolicitudFactura;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Cuadre a cualquier fecha: el estado de cada instante sale de historia_cuadre (V26) y coincide con el vivo. */
class CuadreHistoricoTest extends BaseDePrueba {

    @Autowired
    private CuadreHistorico historia;

    @Autowired
    private FacturaService facturas;

    private record Estado(Cuadre cuadre, List<Map<String, Object>> actores) {
    }

    @Test
    void cadaInstanteDaElCuadreDeEseMomento() {
        Estado inicial = vivo();
        Instant t0 = historia.ahora();

        // t1: una asignación aceptada.
        long contrato = asignar(proveedor, 100, M).id();
        Estado despuesDe1 = vivo();
        Instant t1 = historia.ahora();

        // t2: otro actor, un compromiso verificado y puntos movidos a Agua.
        long ong = cupo.crearActor("ONG del t2", "ong", ROL);
        comprometer(ong, 500);
        cupo.moverPuntos(null, agua, 500, "Más agua", ROL);
        Estado despuesDe2 = vivo();
        Instant t2 = historia.ahora();

        // t3: factura registrada y pagada, retiro parcial y una asignación bloqueada.
        long factura = facturas.registrar(new SolicitudFactura(contrato, "999000001", "F-1", "%096x".formatted(7),
                LocalDate.of(2026, 8, 20), 10, M, null, null), ROL).id();
        jdbc.update("UPDATE factura SET estado = 'pagada' WHERE id = ?", factura);
        long compromisoOng = jdbc.queryForObject("SELECT id FROM compromiso WHERE actor_id = ?", Long.class, ong);
        cupo.retirar(compromisoOng, 200 * M, "Retiro parcial", ROL);
        asignar(proveedor, 10_000, M);   // C1: queda bloqueada y no mueve nada

        assertThat(historia.en(t0).cuadre()).isEqualTo(inicial.cuadre());
        assertThat(historia.en(t1).cuadre()).isEqualTo(despuesDe1.cuadre());
        assertThat(historia.en(t2).cuadre()).isEqualTo(despuesDe2.cuadre());
        assertThat(sinSaldo(historia.en(t2).actores())).isEqualTo(despuesDe2.actores());
        assertThat(historia.en(t1).actores()).hasSize(1);

        Estado ahora = vivo();
        CuadreHistorico.Foto foto = historia.en(historia.ahora());
        assertThat(foto.cuadre()).isEqualTo(ahora.cuadre());
        assertThat(sinSaldo(foto.actores())).isEqualTo(ahora.actores());
        assertThat(foto.exacto()).isTrue();
        assertThat(foto.ultimoBloque()).isNotNull();
        assertThat(foto.cuadre().rubros().stream().mapToLong(r -> r.pagado()).sum()).isEqualTo(10 * M);
        assertThat(foto.cuadre()).isNotEqualTo(despuesDe2.cuadre());
    }

    @Test
    void laHistoriaNoSeEditaNiSeBorra() {
        assertThatThrownBy(() -> jdbc.update("UPDATE historia_cuadre SET datos = '{}'")).hasMessageContaining("solo agregar");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM historia_cuadre")).hasMessageContaining("solo agregar");
    }

    @Test
    void laFechaVaEnHoraDeBogota() {
        Instant ahora = Instant.parse("2026-12-12T20:00:00Z");
        assertThat(CuadreHistorico.leerFecha("2026-12-12T10:30", ahora)).isEqualTo(Instant.parse("2026-12-12T15:30:00Z"));
        assertThat(CuadreHistorico.leerFecha("2026-12-12T10:30:15", ahora)).isEqualTo(Instant.parse("2026-12-12T15:30:15Z"));
        assertThat(CuadreHistorico.leerFecha("2026-12-12T15:30:00Z", ahora)).isEqualTo(Instant.parse("2026-12-12T15:30:00Z"));
        assertThat(CuadreHistorico.leerFecha(null, ahora)).isEqualTo(ahora);
        assertThatThrownBy(() -> CuadreHistorico.leerFecha("12/12/2026", ahora)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CuadreHistorico.leerFecha("2026-12-13T10:00", ahora)).isInstanceOf(IllegalArgumentException.class);
    }

    private Estado vivo() {
        return new Estado(cupo.cuadre(), cupo.actores());
    }

    private static List<Map<String, Object>> sinSaldo(List<Map<String, Object>> actores) {
        return actores.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>(a);
            m.remove("saldo");
            return m;
        }).toList();
    }
}
