package com.hackcroma.colusion;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.colusion.domain.Cotizacion;
import com.hackcroma.colusion.domain.ObjetoSocial;
import com.hackcroma.colusion.domain.Red;
import com.hackcroma.proveedores.domain.FichaRegistro;
import com.hackcroma.proveedores.infrastructure.registro.RegistroSimulado;
import com.hackcroma.shared.Huella;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Red de proveedores: aristas, banderas y huellas. Todas las empresas son ficticias. */
class RedTest {

    private static FichaRegistro ficha(String nit, String direccion, Set<String> reps, Set<String> socios, Set<String> tels) {
        return new FichaRegistro(nit, "Empresa " + nit, null, null, direccion, reps, socios, tels, null, "prueba");
    }

    private static Set<String> docs(String... d) {
        return Set.of(d).stream().map(Huella::documento).collect(Collectors.toSet());
    }

    @Test
    void lasAristasSalenDeLoQueComparten() {
        FichaRegistro a = ficha("900000001", "Calle 10 # 5-20", docs("1.020.304.050"), docs("79.111.222"),
                Set.of(Huella.telefono("+57 601 555 0101")));
        FichaRegistro b = ficha("900000002", "Cll 10 No. 5-20", docs("1020304050"), Set.of(),
                Set.of(Huella.telefono("(601) 555-0101")));
        assertThat(Red.vinculos(a, b)).extracting(Red.Vinculo::tipo)
                .containsExactly("mismo_representante", "mismo_telefono", "misma_direccion");

        // El representante de una es socio de la otra: socio común, no mismo representante.
        FichaRegistro c = ficha("900000003", "Carrera 9 # 8-7", docs("55.666.777"), docs("1020304050"), Set.of());
        assertThat(Red.vinculos(a, c)).extracting(Red.Vinculo::tipo).containsExactly("socio_comun");

        FichaRegistro d = ficha("900000004", "Calle 105 # 20", docs("1"), docs("2"), Set.of());
        assertThat(Red.vinculos(a, d)).as("«10 5-20» no es «105 20»").isEmpty();
        assertThat(Red.vinculos(a, a)).isEmpty();
        assertThat(Red.vinculos(a, null)).isEmpty();
    }

    @Test
    void lasDireccionesCortasNoLigan() {
        assertThat(Red.vinculos(ficha("900000001", "Cl 1", null, null, null), ficha("900000002", "Calle 1", null, null, null)))
                .isEmpty();
    }

    @Test
    void creadaDespuesDelSismoDesdeElDiezDeAgosto() {
        FichaRegistro antes = new FichaRegistro("900000001", "A", LocalDate.of(2026, 8, 9), null, null, null, null, null, null, "x");
        FichaRegistro elDia = new FichaRegistro("900000002", "B", LocalDate.of(2026, 8, 10), null, null, null, null, null, null, "x");
        assertThat(Red.banderas(antes, null)).isEmpty();
        assertThat(Red.banderas(elDia, null)).extracting(Red.Bandera::tipo).containsExactly("creada_despues_sismo");
        assertThat(Red.banderas(elDia, null).getFirst().evidencia()).contains("10/08/2026");
    }

    @Test
    void objetoSocialSoloMarcaLosDescuadresClaros() {
        assertThat(ObjetoSocial.descuadre("6201", "24")).hasValueSatisfying(e -> assertThat(e).contains("CIIU 6201")
                .contains("software").contains("UNSPSC 24").contains("tanques"));
        assertThat(ObjetoSocial.descuadre("6201", "24101500")).as("código completo").isPresent();
        assertThat(ObjetoSocial.descuadre("4663", "24")).as("el comercio vende de todo").isEmpty();
        assertThat(ObjetoSocial.descuadre("3600", "40")).as("no está en la tabla: no se dice nada").isEmpty();
        assertThat(ObjetoSocial.descuadre("6201", "43")).as("tecnología no se evalúa").isEmpty();
        assertThat(ObjetoSocial.descuadre("6201", "26")).as("una UPS sí le cuadra").isEmpty();
        assertThat(ObjetoSocial.descuadre("8610", "42")).as("salud y equipo médico").isEmpty();
        assertThat(ObjetoSocial.descuadre("8610", "72")).isPresent();
        assertThat(ObjetoSocial.descuadre(null, "24")).isEmpty();
        assertThat(ObjetoSocial.descuadre("62", "24")).isEmpty();

        FichaRegistro software = new FichaRegistro("900000001", "A", null, "6201", null, null, null, null, Set.of("43"), "x");
        assertThat(Red.banderas(software, null)).isEmpty();
        assertThat(Red.banderas(software, "24")).extracting(Red.Bandera::tipo).containsExactly("objeto_incoherente");
    }

    @Test
    void lasHuellasNormalizanYNoSeConfunden() {
        assertThat(Huella.documento("1.020.304.050")).isEqualTo(Huella.documento(" 1020304050 "))
                .isEqualTo(Cotizacion.huellaRepresentante("1020-304-050")).hasSize(64);
        String hecha = Huella.documento("1020304050");
        assertThat(Huella.documento(hecha.toUpperCase())).as("una huella ya hecha se deja").isEqualTo(hecha);
        assertThat(Huella.telefono("+57 310 555 0202")).isEqualTo(Huella.telefono("310-555-0202"))
                .isEqualTo(Huella.telefono("573105550202"));
        assertThat(Huella.telefono("123")).isNull();
        assertThat(Huella.telefono("3105550202")).as("un teléfono no choca con un documento igual")
                .isNotEqualTo(Huella.documento("3105550202"));
        assertThat(Huella.documento("  ")).isNull();
    }

    @Test
    void elAnilloSimuladoLlegaADosSaltos() {
        Red red = Red.armar("999000001", simulado(Map.of()), null);
        Map<String, Integer> niveles = red.nodos().stream().collect(Collectors.toMap(Red.Nodo::nit, Red.Nodo::nivel));
        assertThat(niveles).containsExactlyInAnyOrderEntriesOf(Map.of("999000001", 0, "999000002", 1, "999000008", 1,
                "999000007", 2));
        assertThat(red.aristas()).hasSize(4);
        assertThat(arista(red, "999000001", "999000002")).containsExactly("mismo_representante", "misma_direccion");
        assertThat(arista(red, "999000002", "999000007")).containsExactly("socio_comun", "mismo_telefono");
        assertThat(arista(red, "999000007", "999000008")).containsExactly("socio_comun", "misma_direccion");
        assertThat(arista(red, "999000001", "999000008")).containsExactly("mismo_telefono");
        Red.Nodo software = red.nodos().stream().filter(n -> n.nit().equals("999000007")).findFirst().orElseThrow();
        assertThat(software.banderas()).extracting(Red.Bandera::tipo).containsExactly("creada_despues_sismo", "objeto_incoherente");
        assertThat(software.actividad()).contains("software");
        assertThat(red.fuentes()).containsExactly("Registro simulado");
        assertThat(red.toString()).doesNotContain(Huella.documento("SIM-1001")).doesNotContain("SIM-");
    }

    @Test
    void quienCotizoJuntoEntraAunqueNoCompartaNada() {
        Red red = Red.armar("999000003", simulado(Map.of("999000004", new Red.Cooferente("Insumos Ejemplo S.A.S.", 2),
                "999000099", new Red.Cooferente("Sin Registro S.A.S.", 1))), null);
        assertThat(red.nodos()).extracting(Red.Nodo::nit).containsExactly("999000003", "999000004", "999000099");
        assertThat(arista(red, "999000003", "999000004")).containsExactly("cotizan_juntas");
        assertThat(red.aristas().getFirst().vinculos().getFirst().evidencia()).contains("2 veces");
        assertThat(red.nodos().get(2).razonSocial()).isEqualTo("Sin Registro S.A.S.");
    }

    @Test
    void laQuintaSenalDiceLoQueComparteElRegistroSinRepetir() {
        Colusion.Vinculos red = (a, b) -> Red.vinculos(RegistroSimulado.ficha(a).orElse(null), RegistroSimulado.ficha(b).orElse(null));
        Map<String, Long> precios = Map.of("Tanque", 100L);
        Colusion c = Colusion.analizar(List.of(
                new Cotizacion("999000001", "Acueductos", "Calle 10 # 5-20", "", precios),
                new Cotizacion("999000002", "Filtros", "Cll 10 No. 5-20", "", Map.of("Tanque", 130L))), red);
        assertThat(c.senales()).extracting(Colusion.Senal::tipo).containsExactly("misma_direccion", "red_vinculada");
        assertThat(c.senales().getLast().evidencia())
                .isEqualTo("Según el registro, las dos empresas tienen el mismo representante legal.");
        assertThat(c.nivel()).isEqualTo("rojo");

        Colusion sinVinculo = Colusion.analizar(List.of(
                new Cotizacion("999000003", "Techos", "Calle 1", "", precios),
                new Cotizacion("999000004", "Insumos", "Calle 2", "", precios)), red);
        assertThat(sinVinculo.senales()).isEmpty();
    }

    private static List<String> arista(Red red, String a, String b) {
        return red.aristas().stream().filter(x -> Set.of(x.origen(), x.destino()).equals(Set.of(a, b))).findFirst()
                .map(x -> x.vinculos().stream().map(Red.Vinculo::tipo).toList()).orElse(List.of());
    }

    private static Red.Fuente simulado(Map<String, Red.Cooferente> cooferentes) {
        return new Red.Fuente() {
            @Override
            public Optional<FichaRegistro> ficha(String nit, boolean enVivo) {
                return RegistroSimulado.ficha(nit);
            }

            @Override
            public Set<String> candidatos(FichaRegistro ficha) {
                return RegistroSimulado.fichas().stream().filter(o -> !Red.vinculos(ficha, o).isEmpty())
                        .map(FichaRegistro::nit).collect(Collectors.toSet());
            }

            @Override
            public Map<String, Red.Cooferente> cooferentes(String nit) {
                return cooferentes;
            }
        };
    }
}
