package com.hackcroma.ai.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.ai.application.LectorFacturas.Leida;
import com.hackcroma.ai.domain.ChatMessage;
import com.hackcroma.ai.domain.ChatModel;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.junit.jupiter.api.Test;

class LectorFacturasTest {

    private static final String CUFE = "0a1b2c3d4e5f".repeat(8);

    private final ModeloFalso modelo = new ModeloFalso();
    private final LectorFacturas lector = new LectorFacturas(modelo);

    @Test
    void elCufeSaleDelTextoDelPdfYNoDelModelo() throws IOException {
        modelo.responde("\"80\"", "\"36000000\"");

        // En el PDF el CUFE suele venir partido en dos líneas.
        Leida f = lector.leer(pdf("Factura FE-77", "CUFE: " + CUFE.substring(0, 60), CUFE.substring(60)));

        assertThat(f).isEqualTo(new Leida("999000004", "FE-77", CUFE, "2026-12-01", "Botiquines", "80", "450000"));
        assertThat(modelo.recibido).contains("Factura FE-77");
    }

    @Test
    void loQueNoEsConfiableQuedaVacioParaLlenarloAMano() throws IOException {
        byte[] sinCufe = pdf("Factura FE-77", "CUFE: abc123");

        modelo.responde("null", "\"36.000.000\"");
        Leida f = lector.leer(sinCufe);
        assertThat(f.cufe()).as("no tiene 96 caracteres").isEmpty();
        assertThat(f.cantidad()).isEmpty();
        assertThat(f.precioUnitario()).as("sin cantidad no hay precio").isEmpty();

        modelo.responde("\"3\"", "\"100\"");
        assertThat(lector.leer(sinCufe).precioUnitario()).as("no da entero").isEmpty();

        modelo.responde("36.000", "\"100\"");
        assertThat(lector.leer(sinCufe).cantidad()).as("puede ser 36 o 36 mil").isEmpty();
    }

    @Test
    void explicaQueHacerCuandoNoSePuedeLeer() throws IOException {
        byte[] escaneado = pdf();
        assertThatThrownBy(() -> lector.leer(escaneado)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("a mano");
        assertThatThrownBy(() -> lector.leer(new byte[] {1, 2})).isInstanceOf(IllegalArgumentException.class);
        byte[] carta = pdf("Una carta cualquiera");
        modelo.respuesta = "No veo una factura.";
        assertThatThrownBy(() -> lector.leer(carta)).isInstanceOf(IllegalArgumentException.class);
    }

    private static byte[] pdf(String... lineas) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            PDPage pagina = new PDPage();
            doc.addPage(pagina);
            try (PDPageContentStream texto = new PDPageContentStream(doc, pagina)) {
                texto.beginText();
                texto.setFont(new PDType1Font(FontName.HELVETICA), 8);
                texto.setLeading(12);
                texto.newLineAtOffset(40, 700);
                for (String linea : lineas) {
                    texto.showText(linea);
                    texto.newLine();
                }
                texto.endText();
            }
            doc.save(salida);
            return salida.toByteArray();
        }
    }

    private static final class ModeloFalso implements ChatModel {
        private String respuesta;
        private String recibido;

        void responde(String cantidad, String total) {
            respuesta = """
                    ```json
                    {"nit":"999.000.004-1","numero":"FE-77","fecha":"2026-12-01","item":"Botiquines","cantidad":%s,"total":%s}
                    ```""".formatted(cantidad, total);
        }

        @Override
        public String complete(List<ChatMessage> messages) {
            recibido = messages.getLast().content();
            return respuesta;
        }

        @Override
        public void stream(List<ChatMessage> messages, Consumer<String> onToken) {
            throw new UnsupportedOperationException();
        }
    }
}
