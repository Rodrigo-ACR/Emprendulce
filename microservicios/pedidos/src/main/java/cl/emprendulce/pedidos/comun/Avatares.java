package cl.emprendulce.pedidos.comun;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import tools.jackson.databind.json.JsonMapper;

/**
 * Revisa el avatar de una clienta antes de mandarlo a la web o a la app (igual que en Catálogo).
 * Solo deja pasar nombres con forma conocida y colores #RRGGBB, así no se cuela nada raro en el dibujo.
 */
public final class Avatares {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern HEX = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    private Avatares() {}

    /** Nombre del avatar: letras, números y guiones; si no, el de siempre. */
    public static String nombre(String nombre) {
        return nombre != null && nombre.matches("^[a-z0-9-]{1,30}$") ? nombre : "usuario-11";
    }

    /** Colores cambiados del avatar (máximo 40 pares #RRGGBB). Si el JSON viene dañado, sin colores. */
    public static Map<String, String> colores(String json) {
        Map<String, String> limpio = new TreeMap<>();
        if (json == null || json.isBlank()) return limpio;
        try {
            Map<?, ?> m = JSON.readValue(json, Map.class);
            for (var e : m.entrySet()) {
                if (limpio.size() >= 40) break;
                if (e.getKey() instanceof String a && e.getValue() instanceof String b && HEX.matcher(a).matches() && HEX.matcher(b).matches()) {
                    limpio.put(a.toUpperCase(Locale.ROOT), b.toUpperCase(Locale.ROOT));
                }
            }
        } catch (RuntimeException e) {
            return new TreeMap<>();
        }
        return limpio;
    }
}
