package cl.emprendulce.archivos.fotos;

import cl.emprendulce.archivos.comun.ErrorNegocio;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;

/**
 * Revisa un PDF (la resolución sanitaria de una postulación) antes de guardarlo.
 * - Debe empezar como PDF ("%PDF-") y terminar como PDF ("%%EOF").
 * - Máximo 5 MB.
 * - No puede traer partes que ejecutan cosas al abrirlo (JavaScript, abrir programas, archivos escondidos).
 * Además, al entregarlo se manda con una política "sandbox" para que el navegador no ejecute nada.
 */
public final class Pdf {

    public static final int MAXIMO_BYTES = 5 * 1024 * 1024;
    private static final String[] PELIGROSOS = {"/JavaScript", "/JS ", "/JS(", "/JS<", "/Launch", "/EmbeddedFile", "/RichMedia", "/XFA"};

    private Pdf() {}

    /** True si los bytes parecen un PDF (para decidir si se revisa como PDF o como foto). */
    public static boolean esPdf(byte[] d) {
        return d != null && d.length > 5 && new String(d, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-");
    }

    /** Hace las revisiones; si algo no cumple, lanza un error con un mensaje claro. */
    public static void revisar(byte[] d) {
        if (!esPdf(d)) throw mala("El documento debe ser un PDF o una foto.");
        if (d.length > MAXIMO_BYTES) throw mala("El PDF pesa más de 5 MB.");
        // El final del archivo debe tener la marca de fin de PDF (en los últimos 2 KB)
        String fin = new String(d, Math.max(0, d.length - 2048), Math.min(2048, d.length), StandardCharsets.ISO_8859_1);
        if (!fin.contains("%%EOF")) throw mala("El PDF está incompleto o dañado.");
        String todo = new String(d, StandardCharsets.ISO_8859_1);
        for (String p : PELIGROSOS) {
            if (todo.contains(p)) throw mala("Ese PDF trae contenido que no aceptamos (por ejemplo, programas). Prueba con una foto del documento.");
        }
    }

    private static ErrorNegocio mala(String m) { return new ErrorNegocio(HttpStatus.BAD_REQUEST, m); }
}
