package com.hackcroma;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.blockchain.application.LedgerService;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

/** Lo que alguien haría para saltarse el motor: tocar la base, inventar un rol o mandar basura. */
class AuditoriaTest extends BaseDePrueba {

    @Autowired
    private LedgerService ledger;

    @Autowired
    private AlertaService alertas;

    @Test
    void cambiarUnDatoPorFueraDelSistemaSeDetecta() {
        asignar(proveedor, 100, M);
        assertThat(ledger.verify().valid()).isTrue();

        jdbc.update("UPDATE compromiso SET valor = valor * 5");
        assertThat(ledger.verify().valid()).isFalse();
        assertThat(ledger.verify().brokenAt()).isEqualTo(ledger.chain().getLast().id());
        jdbc.update("UPDATE compromiso SET valor = valor / 5");
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void verificarUnCompromisoPorFueraDelSistemaSeDetecta() {
        cupo.comprometer(estado, M, "x", ROL);
        assertThat(ledger.verify().valid()).isTrue();
        jdbc.update("UPDATE compromiso SET verificado = true");
        assertThat(ledger.verify().valid()).isFalse();
    }

    @Test
    void borrarElFinalOTodaLaCadenaSeDetecta() {
        asignar(proveedor, 100, M);
        jdbc.update("DELETE FROM ledger_entries WHERE id = (SELECT max(id) FROM ledger_entries)");
        assertThat(ledger.verify().valid()).isFalse();
        jdbc.update("DELETE FROM ledger_entries");
        assertThat(ledger.verify().valid()).isFalse();
    }

    /** El sello va después del último cambio de cada operación; si no, la propia plataforma parecería adulterada. */
    @Test
    void resolverAlertasYRechazarProveedoresDejaLaAuditoriaAlDia() {
        long dudoso = proveedores.inscribir(solicitud("999000002", "Calle 1"), ROL).id();
        alertas.resolver(alertas.listar().getFirst().id(), true, "Son del mismo edificio", "supervisor");
        assertThat(buscar(dudoso).estado()).isEqualTo("aprobado");
        assertThat(ledger.verify().valid()).isTrue();

        proveedores.inscribir(solicitud("999000003", "Calle 1"), ROL);
        alertas.resolver(alertas.listar().getFirst().id(), false, "Sin soporte", "supervisor");
        assertThat(ledger.verify().valid()).isTrue();

        proveedores.inscribir(new SolicitudProveedor("999000004", "X", LocalDate.of(2015, 1, 1), "3600", "Calle 9", 3, true, true), ROL);
        assertThat(ledger.verify().valid()).isTrue();
    }

    @Test
    void unRolInventadoNoMueveNada() {
        for (String rol : new String[] {"Coordinador", "jefe", ""}) {
            assertThatThrownBy(() -> cupo.comprometer(estado, M, "CDP", rol)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(cupo.cuadre().total()).isEqualTo(1_000 * M);
    }

    @Test
    void quienRevisaNoPideGasto() {
        var s = new SolicitudAsignacion(estado, agua, proveedor, "Pereira", "Agua", "unidad", 1, M, "Resolución 1");
        assertThatThrownBy(() -> cupo.asignar(s, "supervisor")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void losTextosTienenLimiteYNoAceptanCaracteresDeControl() {
        for (String malo : new String[] {"a\u0000b", "motivo\nbloque falso", "x".repeat(501)}) {
            assertThatThrownBy(() -> cupo.comprometer(estado, M, malo, ROL)).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void losNombresNoSeRepitenCambiandoMayusculas() {
        assertThatThrownBy(() -> cupo.crearRubro(" AGUA ", 1, "", ROL)).hasMessageContaining("ya existe");
        assertThatThrownBy(() -> cupo.crearActor("entidad de PRUEBA", "ong", ROL)).hasMessageContaining("ya existe");
        assertThatThrownBy(() -> cupo.crearActor("Otro", null, ROL)).isInstanceOf(IllegalArgumentException.class);
    }
}
