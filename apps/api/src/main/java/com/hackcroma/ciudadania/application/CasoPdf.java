package com.hackcroma.ciudadania.application;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;

/** El texto del caso en una hoja carta, para imprimir y firmar. Fuentes del propio PDF: pesa unos pocos KB. */
final class CasoPdf {

    private static final float MARGEN = 64;
    private static final float ANCHO = PDRectangle.LETTER.getWidth() - 2 * MARGEN;

    private CasoPdf() {
    }

    private record Linea(String texto, PDType1Font fuente, float tamano, float antes) {
    }

    static byte[] generar(String texto, String marca) {
        PDType1Font normal = new PDType1Font(FontName.HELVETICA);
        PDType1Font negrita = new PDType1Font(FontName.HELVETICA_BOLD);
        try (PDDocument pdf = new PDDocument(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            List<Linea> lineas = new ArrayList<>(partir(marca, negrita, 9, 0));
            for (String l : texto.split("\n")) {
                if (l.startsWith("# ")) {
                    lineas.addAll(partir(l.substring(2), negrita, 16, 14));
                } else if (l.startsWith("## ")) {
                    lineas.addAll(partir(l.substring(3), negrita, 11.5f, 12));
                } else {
                    lineas.addAll(partir(l.startsWith("- ") ? "• " + l.substring(2) : l, normal, 11, 5));
                }
            }
            PDPageContentStream hoja = null;
            float y = 0;
            for (Linea l : lineas) {
                float alto = l.tamano() * 1.35f;
                if (hoja == null || y - l.antes() - alto < MARGEN) {
                    if (hoja != null) {
                        hoja.close();
                    }
                    PDPage pagina = new PDPage(PDRectangle.LETTER);
                    pdf.addPage(pagina);
                    hoja = new PDPageContentStream(pdf, pagina);
                    y = PDRectangle.LETTER.getHeight() - MARGEN;
                }
                y -= l.antes() + alto;
                hoja.beginText();
                hoja.setFont(l.fuente(), l.tamano());
                hoja.newLineAtOffset(MARGEN, y);
                hoja.showText(l.texto());
                hoja.endText();
            }
            if (hoja != null) {
                hoja.close();
            }
            pdf.getDocumentInformation().setTitle("Caso ciudadano");
            pdf.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<Linea> partir(String texto, PDType1Font fuente, float tamano, float antes) throws IOException {
        List<Linea> salida = new ArrayList<>();
        StringBuilder linea = new StringBuilder();
        for (String palabra : escribible(texto, fuente).split(" ")) {
            while (ancho(palabra, fuente, tamano) > ANCHO) {   // una palabra más larga que la hoja
                int corte = palabra.length() - 1;
                while (ancho(palabra.substring(0, corte), fuente, tamano) > ANCHO) {
                    corte--;
                }
                salida.add(new Linea(palabra.substring(0, corte), fuente, tamano, salida.isEmpty() ? antes : 0));
                palabra = palabra.substring(corte);
            }
            String junta = linea.isEmpty() ? palabra : linea + " " + palabra;
            if (ancho(junta, fuente, tamano) > ANCHO) {
                salida.add(new Linea(linea.toString(), fuente, tamano, salida.isEmpty() ? antes : 0));
                linea = new StringBuilder(palabra);
            } else {
                linea = new StringBuilder(junta);
            }
        }
        salida.add(new Linea(linea.toString(), fuente, tamano, salida.isEmpty() ? antes : 0));
        return salida;
    }

    private static float ancho(String texto, PDType1Font fuente, float tamano) throws IOException {
        return fuente.getStringWidth(texto) / 1000 * tamano;
    }

    /** Las fuentes estándar no tienen emojis ni otros alfabetos: sale «?» en vez de fallar la descarga. */
    private static String escribible(String texto, PDType1Font fuente) {
        StringBuilder s = new StringBuilder();
        texto.codePoints().forEach(c -> {
            String letra = Character.toString(c);
            try {
                fuente.encode(letra);
                s.append(letra);
            } catch (IOException | IllegalArgumentException e) {
                s.append('?');
            }
        });
        return s.toString();
    }
}
