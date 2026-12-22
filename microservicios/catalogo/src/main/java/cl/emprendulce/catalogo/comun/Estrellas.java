package cl.emprendulce.catalogo.comun;

/** Color de las estrellas según el promedio (igual que la vista v_pastelerias_publicas y la web). */
public final class Estrellas {
    private Estrellas() {}

    public static String color(double promedio, int total) {
        if (total == 0) return "sin_resenas";
        if (promedio >= 4.8) return "ultra";
        if (promedio >= 4.0) return "verde";
        if (promedio >= 3.0) return "amarillo";
        return "rojo";
    }
}
