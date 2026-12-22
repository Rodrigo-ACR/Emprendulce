package cl.emprendulce.postulaciones.comun;

/** RUT chileno: deja el formato limpio y revisa el dígito verificador (módulo 11). */
public final class Rut {
    private Rut() {}

    /** "12.345.678-5" o "12345678 5" -> "12345678-5" (o null si no tiene forma de RUT). */
    public static String limpiar(String rut) {
        if (rut == null) return null;
        String s = rut.replaceAll("[.\\s-]", "").toUpperCase();
        if (!s.matches("\\d{7,8}[0-9K]")) return null;
        return s.substring(0, s.length() - 1) + "-" + s.charAt(s.length() - 1);
    }

    /** True si el dígito verificador corresponde al número. */
    public static boolean valido(String rut) {
        String r = limpiar(rut);
        if (r == null) return false;
        String cuerpo = r.substring(0, r.length() - 2);
        char dv = r.charAt(r.length() - 1);
        int suma = 0, factor = 2;
        for (int i = cuerpo.length() - 1; i >= 0; i--) {
            suma += (cuerpo.charAt(i) - '0') * factor;
            factor = factor == 7 ? 2 : factor + 1;
        }
        int resto = 11 - (suma % 11);
        char esperado = resto == 11 ? '0' : resto == 10 ? 'K' : (char) ('0' + resto);
        return dv == esperado;
    }
}
