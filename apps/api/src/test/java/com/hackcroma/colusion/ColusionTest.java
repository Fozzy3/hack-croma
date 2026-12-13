package com.hackcroma.colusion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.colusion.domain.Colusion;
import com.hackcroma.colusion.domain.Cotizacion;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Señales de acuerdo entre cotizantes. Todos los proveedores son ficticios. */
class ColusionTest {

    private static final String TEXTO = "Entregamos los tanques en el sitio acordado con transporte incluido y personal "
            + "propio para el descargue, garantía de doce meses por defectos de fábrica y reposición en cinco días hábiles";
    private static final String OTRO = "Nuestra oferta cubre fabricación y despacho desde la planta; el cliente recibe en "
            + "bodega, revisa cada unidad y firma la remisión, con soporte telefónico durante el primer año de uso";
    private static final Map<String, Long> PRECIOS = Map.of("Tanque", 1_000_000L, "Filtro", 120_000L, "Tubo", 35_000L);
    private static final Map<String, Long> DISTINTOS = Map.of("Tanque", 1_090_000L, "Filtro", 111_000L, "Tubo", 41_000L);

    @Test
    void cotizacionesIndependientesQuedanEnVerde() {
        Colusion c = analizar(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS),
                cotizacion("900000002", "Carrera 9 # 8-7", OTRO, DISTINTOS));
        assertThat(c.nivel()).isEqualTo("verde");
        assertThat(c.senales()).isEmpty();
    }

    @Test
    void laMismaDireccionEscritaDistintoEsUnaSenal() {
        Colusion c = analizar(cotizacion("900000001", "Calle 10 No. 5-20", TEXTO, PRECIOS),
                cotizacion("900000002", "CL 10 # 5 - 20", OTRO, DISTINTOS));
        assertThat(c.nivel()).isEqualTo("amarillo");
        assertThat(c.senales()).extracting(Colusion.Senal::tipo).containsExactly("misma_direccion");
        assertThat(c.senales().getFirst().proveedores()).containsExactly("Empresa 900000001", "Empresa 900000002");
    }

    @Test
    void direccionesDistintasConLosMismosDigitosNoSeConfunden() {
        Colusion c = analizar(cotizacion("900000001", "Calle 1 # 12-3", TEXTO, PRECIOS),
                cotizacion("900000002", "Calle 11 # 2-3", OTRO, DISTINTOS));
        assertThat(c.senales()).isEmpty();
    }

    @Test
    void unTextoCopiadoConRetoquesEsUnaSenal() {
        Colusion c = analizar(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS),
                cotizacion("900000002", "Carrera 9 # 8-7", TEXTO.replace("cinco", "seis"), DISTINTOS));
        assertThat(c.senales()).extracting(Colusion.Senal::tipo).containsExactly("texto_copiado");
    }

    @Test
    void subirTodosLosPreciosElMismoPorcentajeEsUnaSenal() {
        Map<String, Long> ochoMas = Map.of("tanque ", 1_080_000L, "FILTRO", 129_600L, "Tubo", 37_800L);
        Colusion c = analizar(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS),
                cotizacion("900000002", "Carrera 9 # 8-7", OTRO, ochoMas));
        assertThat(c.senales()).extracting(Colusion.Senal::tipo).containsExactly("precios_calcados");
        assertThat(c.senales().getFirst().evidencia()).contains("8,0 %");
    }

    @Test
    void conMenosDeTresItemsLosPreciosNoPrueban() {
        Colusion c = analizar(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, Map.of("Tanque", 100L, "Tubo", 10L)),
                cotizacion("900000002", "Carrera 9 # 8-7", OTRO, Map.of("Tanque", 110L, "Tubo", 11L)));
        assertThat(c.senales()).isEmpty();
    }

    @Test
    void dosSenalesSobreElMismoParQuedanEnRojo() {
        Colusion c = analizar(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS),
                cotizacion("900000002", "Calle 1 # 2-3", TEXTO, DISTINTOS));
        assertThat(c.nivel()).isEqualTo("rojo");
    }

    @Test
    void dosSenalesDeParesDistintosNoSumanRojo() {
        Colusion c = analizar(cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS),
                cotizacion("900000002", "Calle 1 # 2-3", OTRO, DISTINTOS),
                cotizacion("900000003", "Avenida 7 # 7-7", TEXTO, Map.of("Tanque", 5L)));
        assertThat(c.senales()).hasSize(2);
        assertThat(c.nivel()).isEqualTo("amarillo");
    }

    @Test
    void elMismoRepresentanteLegalEsUnaSenalSinMostrarElDocumento() {
        String huella = Cotizacion.huellaRepresentante("1020304050");
        Colusion c = analizar(
                new Cotizacion("900000001", "Uno", "Calle 1 # 2-3", TEXTO, PRECIOS, "1.020.304.050"),
                new Cotizacion("900000002", "Dos", "Carrera 9 # 8-7", OTRO, DISTINTOS, huella.toUpperCase()),
                new Cotizacion("900000003", "Tres", "Avenida 7 # 7-7", "Proveemos tanques plásticos certificados con "
                        + "instalación opcional por cuenta del comprador y visitas técnicas mensuales durante seis meses",
                        Map.of("Tanque", 5L), "79111222"));
        assertThat(c.nivel()).isEqualTo("amarillo");
        assertThat(c.senales()).extracting(Colusion.Senal::tipo).containsExactly("mismo_representante");
        assertThat(c.senales().getFirst().proveedores()).containsExactly("Uno", "Dos");
        assertThat(c.senales().getFirst().evidencia()).doesNotContain("1020304050").doesNotContain(huella);
    }

    @Test
    void sinRepresentanteNoSeComparaYConOtraSenalQuedaEnRojo() {
        assertThat(analizar(new Cotizacion("900000001", "Uno", "Calle 1 # 2-3", TEXTO, PRECIOS, null),
                new Cotizacion("900000002", "Dos", "Carrera 9 # 8-7", OTRO, DISTINTOS, " ")).nivel()).isEqualTo("verde");
        assertThat(analizar(new Cotizacion("900000001", "Uno", "Calle 1 # 2-3", TEXTO, PRECIOS, "CE 123456"),
                new Cotizacion("900000002", "Dos", "Calle 1 # 2-3", OTRO, DISTINTOS, "ce-123456")).nivel()).isEqualTo("rojo");
        assertThat(Cotizacion.huellaRepresentante("10.203")).hasSize(64).isEqualTo(Cotizacion.huellaRepresentante("10203"));
    }

    @Test
    void pideDosProveedoresDistintosYDatosCompletos() {
        Cotizacion una = cotizacion("900000001", "Calle 1 # 2-3", TEXTO, PRECIOS);
        assertThatThrownBy(() -> analizar(una)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> analizar(una, una)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> analizar(una, cotizacion("900000002", " ", OTRO, PRECIOS)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> analizar(una, cotizacion("900000002", "Calle 2", OTRO, Map.of("Tanque", 0L))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Colusion analizar(Cotizacion... cotizaciones) {
        return Colusion.analizar(List.of(cotizaciones));
    }

    private static Cotizacion cotizacion(String nit, String direccion, String texto, Map<String, Long> precios) {
        return new Cotizacion(nit, "Empresa " + nit, direccion, texto, precios);
    }
}
