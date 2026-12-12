package com.hackcroma.proveedores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.proveedores.domain.Proveedor;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.server.ResponseStatusException;

/** R3, R4 y las alertas de R6 que actúan antes de asignar. */
class ProveedorTest extends BaseDePrueba {

    @Autowired
    private AlertaService alertas;

    @Test
    void unaEmpresaEnReglaQuedaAprobada() {
        assertThat(buscar(proveedor).estado()).isEqualTo("aprobado");
        assertThat(buscar(proveedor).montoMaximo()).isNull();
    }

    @Test
    void cadaSenalDejaAlProveedorEnRevisionConSuMotivo() {
        LocalDate reciente = LocalDate.now().minusMonths(2);
        Proveedor p = proveedores.inscribir(
                new SolicitudProveedor("999000002", "Nueva", reciente, "4711", "  calle 1 ", 0, false, false), ROL);

        assertThat(p.estado()).isEqualTo("revision");
        assertThat(abiertas()).extracting(Alerta::tipo)
                .containsExactlyInAnyOrder("empresa_reciente", "sin_contratos", "sin_beneficiarios", "direccion_repetida");
        assertThat(asignar(p.id(), 1, M).regla()).isEqualTo("P1");
    }

    @Test
    void laMismaDireccionSeReconoceAunqueSeEscribaDistinto() {
        proveedores.inscribir(solicitud("999000002", "Carrera 7 # 12-34"), ROL);
        assertThat(proveedores.inscribir(solicitud("999000003", "Cra. 7 No. 12 - 34"), ROL).estado()).isEqualTo("revision");
        assertThat(proveedores.inscribir(solicitud("999000004", "Carrera 7 # 12-35"), ROL).estado()).isEqualTo("aprobado");
    }

    @Test
    void conAntecedentesSeRechaza() {
        Proveedor p = proveedores.inscribir(
                new SolicitudProveedor("999000002", "X", LocalDate.of(2015, 1, 1), "3600", "Calle 9", 3, true, true), ROL);
        assertThat(p.estado()).isEqualTo("rechazado");
        assertThat(abiertas()).isEmpty();
    }

    @Test
    void elNitSeNormalizaYSuDigitoSeComprueba() {
        assertThat(proveedores.inscribir(solicitud("800.197.268-4", "Calle 8"), ROL).nit()).isEqualTo("800197268");
        assertThatThrownBy(() -> proveedores.inscribir(solicitud("800197268-5", "Calle 7"), ROL))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("dígito");
        assertThatThrownBy(() -> proveedores.inscribir(solicitud("52123456", "Calle 7"), ROL))
                .as("una cédula no entra").isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> proveedores.inscribir(solicitud("800197268", "Calle 6"), ROL))
                .hasMessageContaining("ya existe");
    }

    @Test
    void quienSeInscribeTardeTieneUnMaximoAcumulado() {
        proveedores.fijarPolitica(LocalDate.of(2026, 1, 1), 100 * M, ROL);
        Proveedor tarde = proveedores.inscribir(solicitud("999000002", "Calle 2"), ROL);
        assertThat(tarde.estado()).isEqualTo("aprobado");
        assertThat(tarde.montoMaximo()).isEqualTo(100 * M);

        assertThat(asignar(tarde.id(), 80, M).activa()).isTrue();
        Asignacion segunda = asignar(tarde.id(), 30, M);
        assertThat(segunda.regla()).isEqualTo("P2");
        assertThat(segunda.faltante()).isEqualTo(10 * M);
    }

    @Test
    void elSobreprecioVaARevisionYNoDescuentaCupoHastaLiberarse() {
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.of(M));
        assertThat(asignar(proveedor, 10, 1_300_000).estado()).as("30 % exacto pasa").isEqualTo("aceptada");

        Asignacion cara = asignar(proveedor, 10, 1_300_001);
        assertThat(cara.estado()).isEqualTo("revision");
        assertThat(asignado()).isEqualTo(13 * M);

        alertas.resolver(abiertas().getFirst().id(), true, "Incluye transporte", "revisor");
        assertThat(asignado()).isEqualTo(26 * M + 10);
    }

    @Test
    void liberarNoSaltaElTope() {
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.of(1L));
        asignar(proveedor, 100, M);
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.of(M));
        asignar(proveedor, 250, M);

        long alerta = abiertas().getFirst().id();
        assertThatThrownBy(() -> alertas.resolver(alerta, true, "Se justifica", "revisor"))
                .isInstanceOfSatisfying(ReglaIncumplida.class, e -> assertThat(e.regla()).isEqualTo("C1"));
        assertThat(abiertas()).hasSize(1);
        assertThat(asignado()).isEqualTo(250 * M);
    }

    @Test
    void sinPrecioDeReferenciaLoMiraElRevisor() {
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.empty());
        assertThat(asignar(proveedor, 1, 20 * M).estado()).isEqualTo("revision");
        assertThat(asignado()).isZero();
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("sin_referencia");

        alertas.resolver(abiertas().getFirst().id(), true, "Se comparó con tres cotizaciones", "revisor");
        assertThat(asignado()).isEqualTo(20 * M);
    }

    @Test
    void siNoSePuedeConsultarElPrecioQuedaEnRevision() {
        when(precios.mediana(anyString(), anyString())).thenThrow(new IllegalStateException("sin conexión"));
        assertThat(asignar(proveedor, 1, M).estado()).isEqualTo("revision");
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("precio_sin_verificar");
    }

    @Test
    void laActividadDebeCorresponderAlRubro() {
        jdbc.update("UPDATE rubro SET ciiu = '41,42' WHERE id = ?", agua);
        assertThat(asignar(proveedor, 1, M).estado()).isEqualTo("revision");
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("actividad_distinta");
    }

    @Test
    void soloElRevisorResuelveYConfirmarRechaza() {
        Proveedor p = proveedores.inscribir(solicitud("999000002", "Calle 1"), ROL);
        long alerta = abiertas().getFirst().id();
        assertThatThrownBy(() -> alertas.resolver(alerta, true, "Yo mismo", ROL)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> alertas.resolver(alerta, true, " ", "revisor")).isInstanceOf(IllegalArgumentException.class);

        alertas.resolver(alerta, false, "Es la misma empresa", "revisor");
        assertThat(buscar(p.id()).estado()).isEqualTo("rechazado");
        assertThatThrownBy(() -> alertas.resolver(alerta, true, "Otra vez", "revisor")).isInstanceOf(IllegalArgumentException.class);
    }

    private List<Alerta> abiertas() {
        return alertas.listar().stream().filter(a -> a.estado().equals("abierta")).toList();
    }

    private long asignado() {
        return cupo.cuadre().rubros().getFirst().asignado();
    }
}
