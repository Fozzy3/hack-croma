package com.hackcroma.proveedores;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.hackcroma.BaseDePrueba;
import com.hackcroma.alertas.application.AlertaService;
import com.hackcroma.alertas.domain.Alerta;
import com.hackcroma.cupo.domain.Asignacion;
import com.hackcroma.cupo.domain.PreciosReferencia.Referencia;
import com.hackcroma.cupo.domain.ReglaIncumplida;
import com.hackcroma.cupo.domain.SolicitudAsignacion;
import com.hackcroma.proveedores.domain.Proveedor;
import com.hackcroma.proveedores.domain.SolicitudProveedor;
import com.hackcroma.proveedores.domain.Verificacion;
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
                .containsExactlyInAnyOrder("empresa_reciente", "sin_beneficiarios", "direccion_repetida");
        assertThat(asignar(p.id(), 1, M).regla()).isEqualTo("P1");
    }

    @Test
    void quienMienteEnLosContratosPreviosQuedaEnRevisionConLaEvidencia() {
        when(registro.consultar("999000002")).thenReturn(Optional.of(verificacion(1, 2)));
        Proveedor p = proveedores.inscribir(solicitud("999000002", "Calle 2"), ROL);

        assertThat(p.estado()).isEqualTo("revision");
        assertThat(p.contratosPrevios()).isEqualTo(4);
        assertThat(p.verificacion().contratos()).isEqualTo(1);
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactlyInAnyOrder("contratos_no_coinciden", "multas_secop");
        assertThat(abiertas()).extracting(Alerta::evidencia).anyMatch(e -> e.contains("Declaró 4") && e.contains("aparecen 1"));
    }

    @Test
    void laMatriculaRealDelataUnaEmpresaRecienCreada() {
        LocalDate real = LocalDate.now().minusMonths(1);
        when(registro.consultar("999000002")).thenReturn(Optional.of(
                new Verificacion("SECOP y RUES", 4, real, 0, 3, null)));
        proveedores.inscribir(solicitud("999000002", "Calle 2"), ROL);
        assertThat(abiertas()).extracting(Alerta::tipo)
                .containsExactlyInAnyOrder("empresa_reciente", "matricula_no_coincide", "direccion_en_secop");
    }

    @Test
    void sinVerificacionNuncaSeDaPorBueno() {
        when(registro.consultar("999000002")).thenReturn(Optional.empty());
        when(registro.consultar("999000003")).thenThrow(new IllegalStateException("no responde"));
        for (String nit : List.of("999000002", "999000003")) {
            Proveedor p = proveedores.inscribir(solicitud(nit, "Calle " + nit), ROL);
            assertThat(p.estado()).isEqualTo("revision");
            assertThat(p.verificacion()).isNull();
        }
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("sin_verificar", "sin_verificar");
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
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.of(new Referencia("Agua", M)));
        // Pereira tiene factor geográfico 1,05: la banda ajustada es $1.050.000 y el umbral, 30 % más.
        long umbral = com.hackcroma.cupo.domain.BandaPrecio.de(M, "Pereira, Risaralda").umbral();
        assertThat(umbral).isEqualTo(1_365_000);
        assertThat(asignar(proveedor, 10, umbral).estado()).as("30 % exacto sobre la banda ajustada pasa").isEqualTo("aceptada");

        Asignacion cara = asignar(proveedor, 10, umbral + 1);
        assertThat(cara.estado()).isEqualTo("revision");
        assertThat(asignado()).isEqualTo(10 * umbral);

        alertas.resolver(abiertas().getFirst().id(), true, "Incluye transporte", "supervisor");
        assertThat(asignado()).isEqualTo(20 * umbral + 10);
    }

    @Test
    void liberarNoSaltaElTope() {
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.of(new Referencia("Agua", 1)));
        asignar(proveedor, 100, M);
        when(precios.mediana(anyString(), anyString())).thenReturn(Optional.of(new Referencia("Agua", M)));
        asignar(proveedor, 250, M);

        long alerta = abiertas().getFirst().id();
        assertThatThrownBy(() -> alertas.resolver(alerta, true, "Se justifica", "supervisor"))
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

        alertas.resolver(abiertas().getFirst().id(), true, "Se comparó con tres cotizaciones", "supervisor");
        assertThat(asignado()).isEqualTo(20 * M);
    }

    @Test
    void siNoSePuedeConsultarElPrecioQuedaEnRevision() {
        when(precios.mediana(anyString(), anyString())).thenThrow(new IllegalStateException("sin conexión"));
        assertThat(asignar(proveedor, 1, M).estado()).isEqualTo("revision");
        assertThat(abiertas()).extracting(Alerta::tipo).containsExactly("precio_sin_verificar");
    }

    @Test
    void avisaCuandoOtroActorYaComproLoMismoParaElMunicipio() {
        long ong = cupo.crearActor("Fundación", "ong", ROL);
        comprometer(ong, 100);
        asignar(proveedor, 10, M);

        Asignacion otra = comprar(ong, "pereira", "Bloques de agua");
        assertThat(otra.estado()).isEqualTo("revision");
        assertThat(abiertas()).singleElement().satisfies(a -> {
            assertThat(a.tipo()).isEqualTo("compra_duplicada_actores");
            assertThat(a.evidencia()).as("nombra a los dos actores").contains("Entidad de prueba", "Fundación", "Agua en bloque",
                    "Bloques de agua", "$ 10.000.000", "asignación #");
        });
        assertThat(comprar(ong, "Pereira, Antioquia", "Agua en bloque").estado()).as("homónimo").isEqualTo("aceptada");
        assertThat(comprar(ong, "Armenia, Quindío", "Agua en bloque").estado()).as("otro municipio").isEqualTo("aceptada");
        assertThat(comprar(ong, "Pereira", "Tuberías").estado()).as("otra cosa").isEqualTo("aceptada");
        assertThat(asignar(proveedor, 1, M).estado()).as("el mismo actor puede comprar más, pero otro ya pidió").isEqualTo("revision");

        jdbc.update("UPDATE asignacion SET creada_en = now() - interval '31 days'");
        assertThat(comprar(ong, "Pereira", "Agua en bloque").estado()).as("hace más de 30 días").isEqualTo("aceptada");
    }

    private Asignacion comprar(long actor, String municipio, String item) {
        return cupo.asignar(new SolicitudAsignacion(actor, agua, proveedor, municipio, item, "unidad", 1, M, "Convenio 1"), ROL);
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
        assertThatThrownBy(() -> alertas.resolver(alerta, true, " ", "supervisor")).isInstanceOf(IllegalArgumentException.class);

        alertas.resolver(alerta, false, "Es la misma empresa", "supervisor");
        assertThat(buscar(p.id()).estado()).isEqualTo("rechazado");
        assertThatThrownBy(() -> alertas.resolver(alerta, true, "Otra vez", "supervisor")).isInstanceOf(IllegalArgumentException.class);
    }

    private List<Alerta> abiertas() {
        return alertas.listar().stream().filter(a -> a.estado().equals("abierta")).toList();
    }

    private long asignado() {
        return cupo.cuadre().rubros().getFirst().asignado();
    }
}
