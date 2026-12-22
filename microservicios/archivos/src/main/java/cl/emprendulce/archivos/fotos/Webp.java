package cl.emprendulce.archivos.fotos;

import cl.emprendulce.archivos.comun.ErrorNegocio;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.springframework.http.HttpStatus;

/**
 * Revisa y limpia una foto .webp antes de guardarla.
 *
 * La web ya convierte la foto a .webp en el navegador (y al hacerlo se pierden los datos de la cámara),
 * pero el servidor no confía en eso: alguien podría mandar cualquier cosa directo a la API.
 * Por eso aquí:
 * 1. Se revisa que el archivo tenga la forma de un .webp (cabecera RIFF/WEBP y sus partes).
 * 2. Se le quitan las partes EXIF y XMP, donde pueden venir la ubicación GPS, el modelo del celular, etc.
 * 3. Se abre de verdad como imagen para confirmar que no es otro archivo disfrazado, y se revisa el tamaño.
 */
public final class Webp {

    public static final int MAXIMO_BYTES = 2 * 1024 * 1024;   // 2 MB
    public static final int LADO_MINIMO = 200;
    public static final int LADO_MAXIMO = 2400;

    private Webp() {}

    /** Resultado: los bytes limpios y el ancho y alto de la imagen. */
    public record Limpia(byte[] bytes, int ancho, int alto) {}

    /** Hace las 3 revisiones y devuelve la foto lista para guardar, o lanza un error con un mensaje claro. */
    public static Limpia revisarYLimpiar(byte[] datos) {
        if (datos == null || datos.length == 0) throw mala("La foto llegó vacía.");
        if (datos.length > MAXIMO_BYTES) throw mala("La foto pesa más de 2 MB.");
        byte[] limpios = quitarMetadatos(datos);
        int[] lados = abrirComoImagen(limpios);
        if (lados[0] < LADO_MINIMO || lados[1] < LADO_MINIMO) throw mala("La foto es muy chica: debe medir al menos 200 x 200 píxeles.");
        if (lados[0] > LADO_MAXIMO || lados[1] > LADO_MAXIMO) throw mala("La foto es muy grande: máximo 2400 píxeles por lado.");
        return new Limpia(limpios, lados[0], lados[1]);
    }

    /**
     * Esta parte recorre las partes ("chunks") del .webp y copia todas menos EXIF y XMP.
     * Formato: "RIFF" + tamaño + "WEBP" + partes; cada parte es nombre de 4 letras + tamaño + datos (+1 byte si es impar).
     * Si había una cabecera VP8X, se apagan sus avisos de EXIF y XMP para que coincida con lo que queda.
     */
    static byte[] quitarMetadatos(byte[] d) {
        if (d.length < 20 || !texto(d, 0).equals("RIFF") || !texto(d, 8).equals("WEBP")) throw mala("La foto debe ser .webp.");
        long declarado = entero(d, 4) & 0xFFFFFFFFL;
        if (declarado + 8 > d.length) throw mala("La foto está incompleta.");

        ByteArrayOutputStream partes = new ByteArrayOutputStream();
        boolean tieneImagen = false;
        int vp8xEn = -1;
        int i = 12;
        int fin = (int) (declarado + 8);
        while (i + 8 <= fin) {
            String nombre = texto(d, i);
            long tam = entero(d, i + 4) & 0xFFFFFFFFL;
            long siguiente = i + 8 + tam + (tam % 2);
            if (i + 8 + tam > fin) throw mala("La foto está dañada.");
            // Las animaciones no se aceptan: los productos se muestran con una foto fija
            if (nombre.equals("ANIM") || nombre.equals("ANMF")) throw mala("La foto no puede ser animada.");
            if (nombre.equals("VP8 ") || nombre.equals("VP8L")) tieneImagen = true;
            if (!nombre.equals("EXIF") && !nombre.equals("XMP ")) {
                if (nombre.equals("VP8X")) vp8xEn = partes.size();
                partes.write(d, i, (int) Math.min(siguiente, fin) - i);
            }
            i = (int) siguiente;
        }
        if (!tieneImagen) throw mala("La foto no tiene imagen.");

        byte[] cuerpo = partes.toByteArray();
        if (vp8xEn >= 0) cuerpo[vp8xEn + 8] &= (byte) ~0x0C;   // apaga los avisos de EXIF (0x08) y XMP (0x04)

        ByteBuffer salida = ByteBuffer.allocate(12 + cuerpo.length).order(ByteOrder.LITTLE_ENDIAN);
        salida.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(4 + cuerpo.length)
              .put("WEBP".getBytes(StandardCharsets.US_ASCII)).put(cuerpo);
        return salida.array();
    }

    /** Esta parte abre la foto con el lector de .webp. Si no se puede leer entera, no es una imagen válida. */
    static int[] abrirComoImagen(byte[] d) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(d))) {
            Iterator<ImageReader> lectores = ImageIO.getImageReadersByFormatName("webp");
            if (!lectores.hasNext()) throw new IllegalStateException("Falta el lector de webp");
            ImageReader lector = lectores.next();
            try {
                lector.setInput(in);
                int ancho = lector.getWidth(0), alto = lector.getHeight(0);
                // Antes de abrirla entera, revisa el tamaño (así una "bomba" de millones de píxeles no se carga en memoria)
                if (ancho > LADO_MAXIMO || alto > LADO_MAXIMO) return new int[] {ancho, alto};
                BufferedImage img = lector.read(0);
                return new int[] {img.getWidth(), img.getHeight()};
            } finally {
                lector.dispose();
            }
        } catch (ErrorNegocio e) {
            throw e;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw mala("La foto está dañada o no es una imagen.");
        }
    }

    private static String texto(byte[] d, int i) { return new String(d, i, 4, StandardCharsets.US_ASCII); }
    private static int entero(byte[] d, int i) { return ByteBuffer.wrap(d, i, 4).order(ByteOrder.LITTLE_ENDIAN).getInt(); }
    private static ErrorNegocio mala(String m) { return new ErrorNegocio(HttpStatus.BAD_REQUEST, m); }
}
