package com.hackcroma.ai.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

/** Lo personal se tapa; lo que la IA necesita leer (NIT, valores, CUFE) se queda igual. */
class RedactorPiiTest {

    private static final String CUFE = "3001234567a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f9012345678901234567890ab";

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Escribir a juana.perez@gmail.com hoy            | Escribir a [EMAIL] hoy",
            "correo: CONTACTO@Empresa-Uno.com.co.            | correo: [EMAIL].",
            "C.C. 1.094.123.456 de Pereira                   | C.C. [CEDULA] de Pereira",
            "CC 10941234                                     | CC [CEDULA]",
            "cédula No. 52.345.678                           | cédula No. [CEDULA]",
            "Cedula de ciudadania: 1094123456                | Cedula de ciudadania: [CEDULA]",
            "documento de identidad #  80123456              | documento de identidad #  [CEDULA]",
            "T.I. 1.001.234.567                              | T.I. [CEDULA]",
            "C.E. 456789                                     | C.E. [CEDULA]",
            "Llamar al +57 300 123 4567                      | Llamar al [TEL]",
            "WhatsApp +573001234567                          | WhatsApp [TEL]",
            "fijo +57 (601) 234 5678                         | fijo [TEL]",
            "cel 300-123-4567                                | cel [TEL]",
            "(315) 555 1234 es el de la bodega               | [TEL] es el de la bodega",
            "llamen al 3109876543 mañana                     | llamen al [TEL] mañana",
            "Tel: 606 333 4455                               | Tel: [TEL]",
            "Teléfono 3456789                                | Teléfono [TEL]",
    })
    void tapaLoPersonal(String entrada, String esperada) {
        assertThat(RedactorPii.redactar(entrada)).isEqualTo(esperada);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "NIT 900.123.456-7",
            "NIT: 900123456-7",
            "Proveedor con NIT 900.123.456-7 y contrato de $ 35.000.000",
            "Valor total: 35.000.000",
            "asignó 3.000.000.000 al rubro de agua",
            "Total $3001234567",
            "valor 3201234567 pesos",
            "monto: 3101234567",
            "3001234567 COP",
            "NIT 3001234567",
            "Identificación tributaria (NIT): 900.123.456-7",
            "Identificación: 900.123.456-7",
            "Factura FE-3001 del 2026-09-01, cantidad 120",
            "Contrato CO1.PCCNTR.3001234567",
            "Tope de $ 300.000.000, quedan $ 20.000.000",
            "El cupo es 1.234.567.890",
            "acceso al recurso 'cc' y ti: sin números",
    })
    void dejaLoQueNoEsPersonal(String texto) {
        assertThat(RedactorPii.redactar(texto)).isEqualTo(texto);
    }

    @Test
    void elCufeSeQuedaEnteroAunqueEmpieceComoCelular() {
        String texto = "CUFE: " + CUFE + "\nNIT 900.123.456-7";
        assertThat(RedactorPii.redactar(texto)).isEqualTo(texto);
        assertThat(RedactorPii.redactar("CUFE " + CUFE.toUpperCase())).contains(CUFE.toUpperCase());
    }

    @Test
    void unaFacturaRealistaConservaLoQueElLectorNecesita() {
        String factura = """
                FACTURA ELECTRÓNICA DE VENTA FE-1042
                Vendedor: Agua Limpia S.A.S. NIT 900.123.456-7 Tel. 606 333 4455 ventas@agualimpia.co
                Adquiriente: Juana Pérez C.C. 1.094.123.456 Cel 312 456 7890 juana@correo.com
                Fecha: 2026-09-01  Ítem: Agua en bloque  Cantidad: 120  Total a pagar: $ 35.000.000
                CUFE: %s""".formatted(CUFE);
        String limpia = RedactorPii.redactar(factura);
        assertThat(limpia).contains("NIT 900.123.456-7", "$ 35.000.000", "Cantidad: 120", CUFE, "FE-1042", "2026-09-01")
                .doesNotContain("1.094.123.456", "312 456 7890", "333 4455", "juana@correo.com", "ventas@agualimpia.co")
                .contains("C.C. [CEDULA]", "Cel [TEL]", "Tel. [TEL]", "[EMAIL]");
    }

    @Test
    void losMensajesConservanSuRolYElNuloPasa() {
        List<ChatMessage> limpios = RedactorPii.redactar(List.of(ChatMessage.system("Eres un asistente"),
                ChatMessage.user("mi cédula es 1094123456 y mi correo a@b.co")));
        assertThat(limpios).extracting(ChatMessage::role).containsExactly("system", "user");
        assertThat(limpios.get(1).content()).isEqualTo("mi cédula es [CEDULA] y mi correo [EMAIL]");
        assertThat(RedactorPii.redactar((String) null)).isNull();
        assertThat(RedactorPii.redactarTodos(List.of("Tel 3001234567"))).containsExactly("Tel [TEL]");
    }
}
