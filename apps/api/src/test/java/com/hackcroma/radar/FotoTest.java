package com.hackcroma.radar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hackcroma.radar.domain.Foto;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** La foto de una entrega sale sin EXIF, sin GPS y sin comentarios, re-codificada desde los píxeles. */
class FotoTest {

    @Test
    void unJpegConGpsSaleSinExif() throws IOException {
        byte[] original = conExifYComentario(jpeg(800, 600));
        assertThat(Foto.tieneMetadatos(original)).as("la prueba sí trae EXIF").isTrue();
        assertThat(contiene(original, "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1))).isTrue();
        assertThat(contiene(original, "casa de doña Marta".getBytes(StandardCharsets.UTF_8))).isTrue();

        Foto.Limpia limpia = Foto.limpiar(original);

        assertThat(limpia.tipo()).isEqualTo("image/jpeg");
        assertThat(segmentoApp1Exif(limpia.bytes())).as("sin segmento APP1 'Exif'").isFalse();
        assertThat(Foto.tieneMetadatos(limpia.bytes())).isFalse();
        assertThat(contiene(limpia.bytes(), "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1))).isFalse();
        assertThat(contiene(limpia.bytes(), GPS_LATITUD)).as("ni los bytes de la latitud").isFalse();
        assertThat(contiene(limpia.bytes(), "casa de doña Marta".getBytes(StandardCharsets.UTF_8))).isFalse();
        assertThat(ImageIO.read(new java.io.ByteArrayInputStream(limpia.bytes()))).isNotNull();
        assertThat(limpia.sha256()).hasSize(64);
    }

    @Test
    void reduceLasGrandesYAceptaPng() throws IOException {
        Foto.Limpia grande = Foto.limpiar(jpeg(3000, 1000));
        assertThat(grande.ancho()).isEqualTo(Foto.LADO_SALIDA);
        assertThat(grande.alto()).isEqualTo(533);

        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(40, 30, BufferedImage.TYPE_INT_ARGB), "png", png);
        Foto.Limpia limpia = Foto.limpiar(png.toByteArray());
        assertThat(limpia.tipo()).isEqualTo("image/png");
        assertThat(Foto.tieneMetadatos(limpia.bytes())).isFalse();
    }

    @Test
    void rechazaOtrosFormatosYLasBombas() throws IOException {
        assertThatThrownBy(() -> Foto.limpiar("GIF89a....".getBytes(StandardCharsets.US_ASCII)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("JPEG o PNG");
        assertThatThrownBy(() -> Foto.limpiar(new byte[0])).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Foto.limpiar(new byte[Foto.BYTES_MAXIMO + 1])).isInstanceOf(IllegalArgumentException.class);
        // Un PNG de un solo color pesa poco aunque sea enorme: se rechaza por sus dimensiones, antes de decodificarlo.
        ByteArrayOutputStream bomba = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(Foto.LADO_MAXIMO_ENTRADA + 1, 10, BufferedImage.TYPE_BYTE_BINARY), "png", bomba);
        assertThat(bomba.size()).isLessThan(Foto.BYTES_MAXIMO);
        assertThatThrownBy(() -> Foto.limpiar(bomba.toByteArray()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("demasiado grande");
        // Un JPEG cortado a la mitad.
        byte[] cortado = java.util.Arrays.copyOf(jpeg(100, 100), 200);
        assertThatThrownBy(() -> Foto.limpiar(cortado)).isInstanceOf(IllegalArgumentException.class);
    }

    // ─── utilidades ───

    /** 4°48'18" N: los racionales de GPSLatitude tal como van en el TIFF (big endian). */
    private static final byte[] GPS_LATITUD = ByteBuffer.allocate(24).putInt(4).putInt(1).putInt(48).putInt(1).putInt(18).putInt(1).array();

    private static byte[] jpeg(int ancho, int alto) throws IOException {
        BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < alto; y += 10) {
            for (int x = 0; x < ancho; x++) {
                imagen.setRGB(x, y, 0x3366CC);
            }
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "jpg", salida);
        return salida.toByteArray();
    }

    /**
     * Mete, justo después de SOI, un APP1 con EXIF (IFD0 → GPS IFD con latitud 4°48'18" N) y un comentario COM con
     * texto, como hace un celular.
     */
    private static byte[] conExifYComentario(byte[] jpeg) {
        ByteBuffer tiff = ByteBuffer.allocate(8 + 18 + 4 + 30 + 4 + 24);
        tiff.put("MM".getBytes(StandardCharsets.US_ASCII)).putShort((short) 42).putInt(8);
        // IFD0: una entrada, GPSInfo (0x8825) que apunta al IFD de GPS.
        int gpsIfd = 8 + 2 + 12 + 4;
        tiff.putShort((short) 1).putShort((short) 0x8825).putShort((short) 4).putInt(1).putInt(gpsIfd).putInt(0);
        // GPS IFD: GPSLatitudeRef = "N" y GPSLatitude = 3 racionales.
        int racionales = gpsIfd + 2 + 12 * 2 + 4;
        tiff.putShort((short) 2);
        tiff.putShort((short) 1).putShort((short) 2).putInt(2).put(new byte[] {'N', 0, 0, 0});
        tiff.putShort((short) 2).putShort((short) 5).putInt(3).putInt(racionales);
        tiff.putInt(0);
        tiff.put(GPS_LATITUD);
        byte[] cuerpoTiff = java.util.Arrays.copyOf(tiff.array(), tiff.position());

        byte[] exif = "Exif\0\0".getBytes(StandardCharsets.ISO_8859_1);
        int largoApp1 = 2 + exif.length + cuerpoTiff.length;
        byte[] comentario = "casa de doña Marta, vereda La Florida".getBytes(StandardCharsets.UTF_8);
        ByteBuffer salida = ByteBuffer.allocate(jpeg.length + 2 + largoApp1 + 4 + comentario.length);
        salida.put(jpeg, 0, 2);                                           // SOI
        salida.put((byte) 0xFF).put((byte) 0xE1).putShort((short) largoApp1).put(exif).put(cuerpoTiff);
        salida.put((byte) 0xFF).put((byte) 0xFE).putShort((short) (2 + comentario.length)).put(comentario);
        salida.put(jpeg, 2, jpeg.length - 2);
        return salida.array();
    }

    /** Recorre los segmentos hasta SOS buscando un APP1 que empiece con «Exif». */
    private static boolean segmentoApp1Exif(byte[] b) {
        int i = 2;
        while (i + 4 <= b.length && (b[i] & 0xFF) == 0xFF) {
            int marcador = b[i + 1] & 0xFF;
            if (marcador == 0xDA) {
                return false;
            }
            int largo = ((b[i + 2] & 0xFF) << 8) | (b[i + 3] & 0xFF);
            if (marcador == 0xE1 && largo >= 8 && new String(b, i + 4, 4, StandardCharsets.ISO_8859_1).equals("Exif")) {
                return true;
            }
            i += 2 + largo;
        }
        return false;
    }

    private static boolean contiene(byte[] pajar, byte[] aguja) {
        outer:
        for (int i = 0; i + aguja.length <= pajar.length; i++) {
            for (int j = 0; j < aguja.length; j++) {
                if (pajar[i + j] != aguja[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }
}
