package cl.emprendulce.usuarios.datos;

import cl.emprendulce.usuarios.servicio.ErrorNegocio;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;

/**
 * Revisa y deja ordenados los datos que escribe la persona en "Mis datos".
 * Cada método devuelve el valor ya ordenado (como se guarda) o null si no es válido.
 */
final class Validar {
    private Validar() {}

    /**
     * RUT chileno. Acepta "12.345.678-5", "12345678-5" o "123456785" y revisa el dígito verificador
     * (el cálculo del módulo 11). Devuelve "12345678-5", con la K en mayúscula.
     */
    static String rut(String texto) {
        if (texto == null) return null;
        // Esta parte saca puntos, guiones y espacios, y separa el número del dígito verificador
        String limpio = texto.replaceAll("[.\\-\\s]", "").toUpperCase(Locale.ROOT);
        if (!limpio.matches("^[0-9]{7,8}[0-9K]$")) return null;
        String numero = limpio.substring(0, limpio.length() - 1);
        char dv = limpio.charAt(limpio.length() - 1);
        // Módulo 11: multiplica los dígitos de derecha a izquierda por 2, 3, 4, 5, 6, 7, 2, 3...
        int suma = 0, factor = 2;
        for (int i = numero.length() - 1; i >= 0; i--) {
            suma += (numero.charAt(i) - '0') * factor;
            factor = factor == 7 ? 2 : factor + 1;
        }
        int resto = 11 - (suma % 11);
        char esperado = resto == 11 ? '0' : resto == 10 ? 'K' : (char) ('0' + resto);
        return dv == esperado ? numero + "-" + dv : null;
    }

    /** Celular chileno: acepta "9 1234 5678", "912345678", "56912345678" o "+56912345678". Devuelve "+56912345678". */
    static String celular(String texto) {
        if (texto == null) return null;
        String limpio = texto.replaceAll("[\\s\\-()]", "");
        if (limpio.matches("^9[0-9]{8}$")) return "+56" + limpio;
        if (limpio.matches("^56 ?9[0-9]{8}$")) return "+" + limpio;
        if (limpio.matches("^\\+569[0-9]{8}$")) return limpio;
        return null;
    }

    /** Nombre: letras (con tildes y ñ), espacios, puntos, guiones y apóstrofos, de 2 a 80. Junta espacios repetidos. */
    static String nombre(String texto) {
        if (texto == null) return null;
        String limpio = texto.strip().replaceAll("\\s+", " ");
        return limpio.matches("^[\\p{L} .'\\-]{2,80}$") ? limpio : null;
    }

    /**
     * Texto libre corto de una dirección (alias, calle, número, depto, referencia): sin < > { } ni \, hasta "maximo" letras.
     * Devuelve null si viene vacío. Si es muy largo o trae esos caracteres, avisa qué campo está mal.
     */
    static String texto(String texto, int maximo, String campo) {
        if (texto == null || texto.isBlank()) return null;
        String limpio = texto.strip().replaceAll("\\s+", " ");
        if (limpio.length() > maximo) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, campo + ": máximo " + maximo + " caracteres.");
        }
        if (limpio.matches(".*[<>{}\\\\].*")) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, campo + ": no puede tener < > { } ni \\.");
        }
        return limpio;
    }

    /** Las 52 comunas de la Región Metropolitana (las pastelerías de Emprendulce despachan en Santiago). */
    static final Set<String> COMUNAS = Set.of(
            "Alhué", "Buin", "Calera de Tango", "Cerrillos", "Cerro Navia", "Colina", "Conchalí", "Curacaví", "El Bosque",
            "El Monte", "Estación Central", "Huechuraba", "Independencia", "Isla de Maipo", "La Cisterna", "La Florida",
            "La Granja", "La Pintana", "La Reina", "Lampa", "Las Condes", "Lo Barnechea", "Lo Espejo", "Lo Prado", "Macul",
            "Maipú", "María Pinto", "Melipilla", "Ñuñoa", "Padre Hurtado", "Paine", "Pedro Aguirre Cerda", "Peñaflor",
            "Peñalolén", "Pirque", "Providencia", "Pudahuel", "Puente Alto", "Quilicura", "Quinta Normal", "Recoleta",
            "Renca", "San Bernardo", "San Joaquín", "San José de Maipo", "San Miguel", "San Pedro", "San Ramón", "Santiago",
            "Talagante", "Tiltil", "Vitacura");

    /** Busca la comuna sin importar mayúsculas ni tildes ("nunoa" encuentra "Ñuñoa"). Devuelve el nombre oficial o null. */
    static String comuna(String texto) {
        if (texto == null) return null;
        String buscada = sinTildes(texto.strip());
        return COMUNAS.stream().filter(c -> sinTildes(c).equals(buscada)).findFirst().orElse(null);
    }

    /** "Ñuñoa" -> "nunoa" (para comparar sin tildes ni mayúsculas). */
    private static String sinTildes(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
