package com.hackcroma.rendicion;

import static org.assertj.core.api.Assertions.assertThat;

import com.hackcroma.rendicion.domain.Guion;
import com.hackcroma.rendicion.domain.VerificadorTexto;
import com.hackcroma.rendicion.domain.VerificadorTexto.Cifra;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Puro, sin Spring ni base: cada cifra del guion tiene que estar en los hechos. */
class VerificadorTextoTest {

    private static List<String> canonicas(String texto) {
        return VerificadorTexto.extraer(texto).stream().map(Cifra::canonica).toList();
    }

    private static List<String> tipos(String texto) {
        return VerificadorTexto.extraer(texto).stream().map(Cifra::tipo).toList();
    }

    @Nested
    class Extraer {

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource(delimiter = '|', value = {
                "Hay 12 contratos.                          | 12",
                "Por 1.234.567 pesos.                       | 1234567",
                "Por $ 1.234.567.                           | 1234567",
                "Por $1.234.567.                            | 1234567",
                "Por $ 1.234 millones.                      | 1234000000",
                "Por 1.234 millones de pesos.               | 1234000000",
                "Por 2.346 millones de pesos.               | 2346000000",
                "Por 1,5 millones de pesos.                 | 1500000",
                "Por 1,2 billones.                          | 1200000000000",
                "Por 1 billón de pesos.                     | 1000000000000",
                "Por un millón de pesos y 1 millón.         | 1000000",
                "Por 3 mil millones.                        | 3000000000",
                "Por 35 mil pesos.                          | 35000",
                "Por $1.000 M.                              | 1000000000",
                "Por 1.000 MM.                              | 1000000000",
                "El 35 % fue directo.                       | 35",
                "El 35% fue directo.                        | 35",
                "El 35 por ciento fue directo.              | 35",
                "El 35,5 % fue directo.                     | 35.5",
                "El índice es 0,82.                         | 0.82",
                "El índice es 0.82.                         | 0.82",
                "Son 1.234,5 toneladas.                     | 1234.5",
                "Son 1,234,567 en inglés.                   | 1234567",
                "Son 2.5 en inglés.                         | 2.5",
                "Es el 1.000.                               | 1000",
                "Hay doce alertas.                          | 12",
                "Hay treinta y cinco alertas.               | 35",
                "Hay veintidós reportes.                    | 22",
                "Hay doce millones de pesos.                | 12000000",
                "Hay cien hogares.                          | 100",
                "Solo cero reportes.                        | 0",
                "Código V24 en la base.                     | 24",
                "Treinta por ciento.                        | 30",
        })
        void unaCifra(String texto, String esperado) {
            assertThat(canonicas(texto)).as(texto).containsExactly(esperado);
        }

        @Test
        void losArticulosYLasPalabrasQueContienenNumerosNoCuentan() {
            assertThat(VerificadorTexto.extraer("Un contrato y una alerta en todos los municipios, entonces nada.")).isEmpty();
            assertThat(VerificadorTexto.extraer("La ciencia dice que la doceava parte es poca.")).isEmpty();
            assertThat(VerificadorTexto.extraer(null)).isEmpty();
            assertThat(VerificadorTexto.extraer("  ")).isEmpty();
        }

        @Test
        void tiposDeCifra() {
            assertThat(tipos("$ 5 millones, 35 %, 12 contratos, 3 millones de pesos, 10 de agosto de 2026 y NIT 900.123.456-7"))
                    .containsExactly(VerificadorTexto.DINERO, VerificadorTexto.PORCENTAJE, VerificadorTexto.NUMERO,
                            VerificadorTexto.DINERO, VerificadorTexto.FECHA, VerificadorTexto.NIT);
        }

        @Test
        void variasEnOrdenDeAparicion() {
            assertThat(canonicas("Hay 3 contratos por $ 1.234 millones y el 35 % fue directo; 3 más en revisión."))
                    .containsExactly("3", "1234000000", "35", "3");
        }

        @Test
        void fechas() {
            assertThat(canonicas("El sismo del 10 de agosto de 2026.")).containsExactly("fecha:2026-08-10");
            assertThat(canonicas("Desde el 10 de agosto.")).containsExactly("fecha:08-10");
            assertThat(canonicas("Corte 2026-12-12.")).containsExactly("fecha:2026-12-12");
            assertThat(canonicas("Corte 12/12/2026.")).containsExactly("fecha:2026-12-12");
            assertThat(canonicas("El 1 de Septiembre del 2026.")).containsExactly("fecha:2026-09-01");
            // Un día imposible no es fecha: quedan los números sueltos.
            assertThat(canonicas("El 45/13/2026.")).containsExactly("45", "13", "2026");
        }

        @Test
        void nit() {
            assertThat(canonicas("NIT 900.123.456-7")).containsExactly("nit:900123456");
            assertThat(canonicas("NIT: 900123456")).containsExactly("nit:900123456");
            assertThat(canonicas("con el nit No. 900123456-7.")).containsExactly("nit:900123456");
            assertThat(canonicas("la empresa 900123456-7 firmó")).containsExactly("nit:900123456");
            assertThat(canonicas("la empresa 900.123.456-7 firmó")).containsExactly("nit:900123456");
            // Sin la palabra NIT ni dígito de verificación es un número más (y también tiene que estar en los hechos).
            assertThat(tipos("Son 900.000.000 pesos")).containsExactly(VerificadorTexto.DINERO);
        }
    }

    @Nested
    class Permitidas {

        @Test
        void recorreNumerosTextosListasYMapasPeroNoLasClaves() {
            Map<String, Object> hechos = new LinkedHashMap<>();
            hechos.put("contratos", 3);
            hechos.put("valor", 1234567890L);
            hechos.put("valor_texto", "1.235 millones de pesos");
            hechos.put("indice", 0.82);
            hechos.put("porcentaje", 35.0);
            hechos.put("emergencia", "Sismo del 10 de agosto de 2026");
            hechos.put("lista", List.of(Map.of("tipo", "x", "abiertas", 2)));
            hechos.put("nulo", null);
            hechos.put("disponible", true);
            hechos.put("campo_99", "sin cifras");
            assertThat(VerificadorTexto.permitidas(hechos)).containsExactlyInAnyOrder(
                    "3", "1234567890", "1235000000", "0.82", "35", "fecha:2026-08-10", "fecha:08-10", "2026", "2");
        }
    }

    @Nested
    class Verificar {

        private final Map<String, Object> hechos = Map.of(
                "contratos", 3,
                "valor", 1234567890L,
                "valor_texto", "1.235 millones de pesos",
                "porcentaje_directa", 35,
                "indice", 0.82,
                "emergencia", "Sismo del 10 de agosto de 2026",
                "alertas", 2);

        @Test
        void todoEnLosHechosPasaEntero() {
            String guion = "En Pereira hay 3 contratos por 1.235 millones de pesos. El 35 % fue directo. "
                    + "Hay 2 alertas abiertas. El índice de cobertura es 0,82. Emergencia: sismo del 10 de agosto de 2026.";
            var r = VerificadorTexto.verificar(guion, hechos);
            assertThat(r.limpio()).isTrue();
            assertThat(r.texto()).isEqualTo(guion);
            assertThat(r.aceptadas()).hasSize(5);
        }

        @Test
        void mismaCifraConOtraEscrituraPasa() {
            var r = VerificadorTexto.verificar("Son $ 1.235 millones. Son 1.234.567.890 pesos. Son 35 por ciento. Son tres.", hechos);
            assertThat(r.limpio()).isTrue();
        }

        @Test
        void unaCifraInventadaTumbaSoloSuFrase() {
            var r = VerificadorTexto.verificar("Hay 3 contratos. Se ahorraron 500 millones de pesos. Hay 2 alertas.", hechos);
            assertThat(r.texto()).isEqualTo("Hay 3 contratos. Hay 2 alertas.");
            assertThat(r.rechazadas()).singleElement().satisfies(x -> {
                assertThat(x.frase()).isEqualTo("Se ahorraron 500 millones de pesos.");
                assertThat(x.cifras()).containsExactly("500 millones de pesos");
                assertThat(x.motivo()).contains("500 millones de pesos").contains("no está en los hechos");
            });
        }

        @Test
        void redondearPorSuCuentaNoPasa() {
            // Los hechos dicen 1.235 millones; «1.200 millones» o «1,2 mil millones» son cifras nuevas.
            var r = VerificadorTexto.verificar("Son 1.200 millones. Son 1,2 mil millones. Son 1.234,6 millones.", hechos);
            assertThat(r.rechazadas()).hasSize(3);
            assertThat(r.texto()).isEmpty();
            // Y un porcentaje redondeado distinto tampoco: 35 pasa, 35,4 no.
            assertThat(VerificadorTexto.verificar("El 35,4 % fue directo.", hechos).limpio()).isFalse();
        }

        @Test
        void sumarONumerosEnPalabrasQueNoEstanNoPasa() {
            var r = VerificadorTexto.verificar("Entre todo son 5 alertas. Hay doce contratos.", hechos);
            assertThat(r.rechazadas()).extracting(VerificadorTexto.Rechazo::cifras)
                    .containsExactly(List.of("5"), List.of("doce"));
        }

        @Test
        void nitYFechasDesconocidosNoPasan() {
            var r = VerificadorTexto.verificar("Contrató el NIT 900.123.456-7. Fue el 11 de agosto. En 2026 hubo 3.", hechos);
            assertThat(r.rechazadas()).hasSize(2);
            assertThat(r.aceptadas()).containsExactly("En 2026 hubo 3.");
        }

        @Test
        void variasCifrasMalasEnUnaFraseSeListanTodas() {
            var r = VerificadorTexto.verificar("Hay 7 contratos y 9 alertas.", hechos);
            assertThat(r.rechazadas().getFirst().cifras()).containsExactly("7", "9");
            assertThat(r.rechazadas().getFirst().motivo()).startsWith("las cifras");
        }

        @Test
        void textoSinCifrasPasa() {
            assertThat(VerificadorTexto.verificar("Una alerta es un riesgo, no una acusación.", hechos).limpio()).isTrue();
        }
    }

    @Nested
    class Frases {

        @Test
        void partePorPuntoSeguidoDeEspacioYNoPorLosMiles() {
            assertThat(VerificadorTexto.frases("Son $ 1.234 millones. ¿Y el resto? ¡Nada!  Fin…  Otra"))
                    .containsExactly("Son $ 1.234 millones.", "¿Y el resto?", "¡Nada!", "Fin…", "Otra");
            assertThat(VerificadorTexto.frases("")).isEmpty();
        }
    }

    @Nested
    class Plantilla {

        @Test
        void pesosEnTexto() {
            assertThat(Guion.pesosTexto(0)).isEqualTo("0 pesos");
            assertThat(Guion.pesosTexto(850_000)).isEqualTo("850.000 pesos");
            assertThat(Guion.pesosTexto(1_000_000)).isEqualTo("1 millón de pesos");
            assertThat(Guion.pesosTexto(1_540_000)).isEqualTo("1,5 millones de pesos");
            assertThat(Guion.pesosTexto(12_600_000)).isEqualTo("13 millones de pesos");
            assertThat(Guion.pesosTexto(2_345_678_900L)).isEqualTo("2.346 millones de pesos");
            assertThat(Guion.pesosTexto(1_240_000_000_000L)).isEqualTo("1,2 billones de pesos");
        }

        @Test
        void laPlantillaSiemprePasaElVerificador() {
            Map<String, Object> hechos = new LinkedHashMap<>();
            hechos.put("municipio", "Pereira");
            hechos.put("departamento", "Risaralda");
            hechos.put("emergencia", "Sismo del 10 de agosto de 2026");
            hechos.put("fecha_corte", "12 de diciembre de 2026");
            hechos.put("plataforma", Map.of("contratos", 3, "valor", 120_400_000L, "valor_texto", Guion.pesosTexto(120_400_000L),
                    "en_revision", 1, "valor_en_revision_texto", Guion.pesosTexto(7_250_000), "dinero_frenado", 45_000_000L,
                    "dinero_frenado_texto", Guion.pesosTexto(45_000_000)));
            hechos.put("secop", Map.of("disponible", true, "contratos", 14, "valor_texto", Guion.pesosTexto(2_345_678_900L),
                    "porcentaje_directa", 35));
            hechos.put("alertas_abiertas", Map.of("total", 4, "control_previo",
                    List.of(Map.of("tipo", "entrega_incompleta", "abiertas", 2)), "ciudadanas", 1, "ayuda_duplicada", 1));
            hechos.put("reportes_ciudadanos", 5);
            hechos.put("cobertura_ayuda", Map.of("hogares_afectados", 120, "entregas", 98, "indice", 0.82));

            String guion = Guion.plantilla(hechos);
            var r = VerificadorTexto.verificar(guion, hechos);
            assertThat(r.rechazadas()).isEmpty();
            assertThat(guion).contains("Pereira, Risaralda").contains("3 contratos aceptados por 120 millones de pesos")
                    .contains("1 contrato más está en revisión por 7,3 millones de pesos")
                    .contains("el 35 % del valor").contains("4 alertas abiertas: 2 de entrega incompleta, 1 ciudadana y 1 por ayuda duplicada")
                    .contains("0,82").contains("Datos al 12 de diciembre de 2026.");
            assertThat(guion.split("\\s+").length).isLessThanOrEqualTo(Guion.PALABRAS_MAXIMAS + 20);
        }

        @Test
        void plantillaSinDatos() {
            Map<String, Object> hechos = Map.of("municipio", "Salento", "plataforma", Map.of(), "secop", Map.of("disponible", false),
                    "alertas_abiertas", Map.of("total", 0), "reportes_ciudadanos", 0);
            String guion = Guion.plantilla(hechos);
            assertThat(guion).isEqualTo("Rendición de cuentas de Salento. En la plataforma no hay contratos aceptados en este "
                    + "municipio. No hay alertas abiertas. No hay reportes ciudadanos.");
            assertThat(VerificadorTexto.verificar(guion, hechos).limpio()).isTrue();
        }

        @Test
        void acotarCortaPorFrases() {
            String larga = "Una frase de cinco palabras. ".repeat(40).strip();
            String corta = Guion.acotar(larga);
            assertThat(corta.split("\\s+").length).isLessThanOrEqualTo(Guion.PALABRAS_MAXIMAS);
            assertThat(corta).endsWith(".");
        }
    }
}
