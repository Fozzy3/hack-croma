package com.hackcroma.radar.domain;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Iterator;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.ImageOutputStream;

/**
 * La foto de una entrega, limpia. Un celular mete en el archivo el GPS exacto de la casa, la marca y el serial del
 * equipo y la hora: todo eso va en EXIF, XMP o comentarios. Aquí se decodifica a píxeles y se vuelve a codificar
 * desde cero, así que nada de eso sobrevive. El original nunca se guarda ni se sirve.
 *
 * <ul>
 *   <li>Solo JPEG y PNG, reconocidos por sus primeros bytes, no por lo que diga quien la manda.</li>
 *   <li>Antes de decodificar se miran las dimensiones: una imagen de 50.000 × 50.000 píxeles cabe en pocos KB y
 *   tumbaría la API (bomba de descompresión).</li>
 *   <li>Se reduce a {@link #LADO_SALIDA} píxeles por lado: basta para ver si llegaron los tanques.</li>
 * </ul>
 *
 * ponytail: la orientación EXIF se pierde con lo demás; una foto girada en el celular puede verse de lado.
 */
public final class Foto {

    /** El cuerpo JSON de la API tiene tope de 1 MB y la foto va en base64 (+33 %). */
    public static final int BYTES_MAXIMO = 700_000;
    public static final int LADO_MAXIMO_ENTRADA = 8_000;
    public static final long PIXELES_MAXIMO = 40_000_000L;
    public static final int LADO_SALIDA = 1_600;

    public static final String JPEG = "image/jpeg";
    public static final String PNG = "image/png";

    private Foto() {
    }

    public record Limpia(String tipo, int ancho, int alto, byte[] bytes, String sha256) {
    }

    public static Limpia limpiar(byte[] original) {
        if (original == null || original.length == 0) {
            throw new IllegalArgumentException("la foto está vacía");
        }
        if (original.length > BYTES_MAXIMO) {
            throw new IllegalArgumentException("la foto pasa de %d KB".formatted(BYTES_MAXIMO / 1000));
        }
        String tipo = tipo(original);
        if (tipo == null) {
            throw new IllegalArgumentException("solo se aceptan fotos JPEG o PNG");
        }
        BufferedImage imagen = leer(original, tipo);
        BufferedImage limpia = reducir(imagen, tipo);
        byte[] bytes = escribir(limpia, tipo);
        if (tieneMetadatos(bytes)) {
            // No debería pasar nunca: ImageIO escribe sin EXIF si no se le da. Si pasa, mejor no guardar nada.
            throw new IllegalStateException("la foto re-codificada todavía trae metadatos");
        }
        return new Limpia(tipo, limpia.getWidth(), limpia.getHeight(), bytes, sha256(bytes));
    }

    /** Por los primeros bytes. null si no es JPEG ni PNG. */
    public static String tipo(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return JPEG;
        }
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};
        if (b.length >= png.length) {
            for (int i = 0; i < png.length; i++) {
                if (b[i] != png[i]) {
                    return null;
                }
            }
            return PNG;
        }
        return null;
    }

    private static BufferedImage leer(byte[] original, String tipo) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(original))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReadersByMIMEType(tipo);
            if (in == null || !lectores.hasNext()) {
                throw new IllegalArgumentException("no se pudo leer la foto");
            }
            ImageReader lector = lectores.next();
            try {
                // ignoreMetadata: ni siquiera se leen EXIF ni XMP.
                lector.setInput(in, true, true);
                int ancho = lector.getWidth(0);
                int alto = lector.getHeight(0);
                if (ancho <= 0 || alto <= 0 || ancho > LADO_MAXIMO_ENTRADA || alto > LADO_MAXIMO_ENTRADA
                        || (long) ancho * alto > PIXELES_MAXIMO) {
                    throw new IllegalArgumentException("la foto es demasiado grande: máximo %d píxeles por lado"
                            .formatted(LADO_MAXIMO_ENTRADA));
                }
                BufferedImage imagen = lector.read(0);
                if (imagen == null) {
                    throw new IllegalArgumentException("no se pudo leer la foto");
                }
                return imagen;
            } finally {
                lector.dispose();
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof IllegalArgumentException iae) {
                throw iae;
            }
            // JPEG en CMYK, archivos cortados o mal formados: no se aceptan.
            throw new IllegalArgumentException("no se pudo leer la foto; mándala como JPEG o PNG normal", e);
        }
    }

    /** A RGB (o ARGB en PNG) y como mucho {@link #LADO_SALIDA} por lado. Copiar los píxeles deja atrás todo lo demás. */
    private static BufferedImage reducir(BufferedImage imagen, String tipo) {
        int ancho = imagen.getWidth();
        int alto = imagen.getHeight();
        double escala = Math.min(1.0, (double) LADO_SALIDA / Math.max(ancho, alto));
        int nuevoAncho = Math.max(1, (int) Math.round(ancho * escala));
        int nuevoAlto = Math.max(1, (int) Math.round(alto * escala));
        BufferedImage salida = new BufferedImage(nuevoAncho, nuevoAlto,
                PNG.equals(tipo) ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = salida.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            if (!PNG.equals(tipo)) {
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(0, 0, nuevoAncho, nuevoAlto);
            }
            g.drawImage(imagen, 0, 0, nuevoAncho, nuevoAlto, null);
        } finally {
            g.dispose();
        }
        return salida;
    }

    private static byte[] escribir(BufferedImage imagen, String tipo) {
        ImageWriter escritor = ImageIO.getImageWritersByMIMEType(tipo).next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream out = ImageIO.createImageOutputStream(bytes)) {
            escritor.setOutput(out);
            ImageWriteParam param = escritor.getDefaultWriteParam();
            if (JPEG.equals(tipo)) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(0.85f);
            }
            // Sin metadatos de entrada (null): el JPEG sale solo con su cabecera JFIF.
            escritor.write(null, new IIOImage(imagen, null, null), param);
        } catch (IOException e) {
            throw new IllegalStateException("no se pudo re-codificar la foto", e);
        } finally {
            escritor.dispose();
        }
        return bytes.toByteArray();
    }

    /**
     * ¿Trae metadatos que puedan ubicar o identificar? En JPEG: segmentos APP1 (EXIF y XMP), APP13 (IPTC) o COM
     * (comentarios). En PNG: fragmentos eXIf, tEXt, zTXt o iTXt.
     */
    public static boolean tieneMetadatos(byte[] b) {
        String tipo = tipo(b);
        if (JPEG.equals(tipo)) {
            int i = 2;
            while (i + 4 <= b.length && (b[i] & 0xFF) == 0xFF) {
                int marcador = b[i + 1] & 0xFF;
                if (marcador == 0xDA || marcador == 0xD9) {
                    return false;   // empiezan los datos de la imagen: ya no hay segmentos de metadatos
                }
                if (marcador == 0xE1 || marcador == 0xED || marcador == 0xFE) {
                    return true;
                }
                int largo = ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF);
                i += 2 + largo;
            }
            return false;
        }
        if (PNG.equals(tipo)) {
            int i = 8;
            while (i + 8 <= b.length) {
                long largo = ((b[i] & 0xFFL) << 24) | ((b[i + 1] & 0xFF) << 16) | ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF);
                String nombre = new String(b, i + 4, 4, java.nio.charset.StandardCharsets.US_ASCII);
                if (nombre.equals("eXIf") || nombre.equals("tEXt") || nombre.equals("zTXt") || nombre.equals("iTXt")) {
                    return true;
                }
                i += 12 + (int) largo;
            }
        }
        return false;
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("no hay SHA-256 en esta JVM", e);
        }
    }
}
