package com.hackcroma.radar.domain;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import javax.imageio.ImageIO;

/** Dibuja el QR de un enlace, en PNG para imprimir o en SVG para que escale sin perder nitidez. */
public final class CodigoQr {

    /** Píxeles por módulo en el PNG: ~400 px para un enlace corto, nítido al imprimirlo en media carta. */
    private static final int ESCALA = 10;

    private CodigoQr() {
    }

    /** Corrección de errores M (15 %): aguanta una hoja arrugada o un poco de barro. */
    static BitMatrix matriz(String texto) {
        try {
            return new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0,
                    Map.of(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M, EncodeHintType.MARGIN, 4));
        } catch (WriterException e) {
            throw new IllegalStateException("no se pudo armar el QR", e);
        }
    }

    public static byte[] png(String texto) {
        BitMatrix m = matriz(texto);
        BufferedImage imagen = new BufferedImage(m.getWidth() * ESCALA, m.getHeight() * ESCALA, BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < imagen.getHeight(); y++) {
            for (int x = 0; x < imagen.getWidth(); x++) {
                imagen.setRGB(x, y, m.get(x / ESCALA, y / ESCALA) ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        try {
            ImageIO.write(imagen, "png", salida);
        } catch (IOException e) {
            throw new IllegalStateException("no se pudo escribir el PNG del QR", e);
        }
        return salida.toByteArray();
    }

    /** Un solo `path` con un cuadrito por módulo. Sin texto: el SVG no dice de qué entrega es. */
    public static String svg(String texto) {
        BitMatrix m = matriz(texto);
        StringBuilder d = new StringBuilder();
        for (int y = 0; y < m.getHeight(); y++) {
            for (int x = 0; x < m.getWidth(); x++) {
                if (m.get(x, y)) {
                    d.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
                }
            }
        }
        return """
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 %d %d" width="%d" height="%d" shape-rendering="crispEdges">\
                <rect width="100%%" height="100%%" fill="#fff"/><path fill="#000" d="%s"/></svg>
                """.formatted(m.getWidth(), m.getHeight(), m.getWidth() * ESCALA, m.getHeight() * ESCALA, d);
    }
}
