package cl.emprendulce.archivos.sitio;

/**
 * Cómo se acomoda la imagen dentro de su mitad del banner (lo elige el admin).
 * - x: posición horizontal, de 0 (se ve el lado izquierdo de la foto) a 100 (el derecho). 50 = centro.
 * - y: posición vertical, de 0 (arriba) a 100 (abajo). 50 = centro.
 * - zoom: cuánto se acerca, de 100 (tamaño normal) a 200 (el doble).
 */
public record Ajuste(int x, int y, int zoom) {

    /** Imagen centrada y sin acercar: lo que se usa al subir una imagen nueva. */
    public static final Ajuste CENTRADO = new Ajuste(50, 50, 100);

    /** true si los tres valores están dentro de sus rangos (si no, el servidor lo rechaza). */
    public boolean esValido() {
        return x >= 0 && x <= 100 && y >= 0 && y <= 100 && zoom >= 100 && zoom <= 200;
    }
}
