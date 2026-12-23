package cl.emprendulce.notificaciones.correo;

import cl.emprendulce.notificaciones.config.PropiedadesCorreo;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Las plantillas de correo (18) (resources/plantillas). Se cargan una vez al arrancar.
 * Cada plantilla tiene variables {{nombre}}, {{codigo}}... que aquí se reemplazan por los datos reales.
 */
@Component
public class Plantillas {

    private static final Pattern VARIABLE = Pattern.compile("\\{\\{(\\w+)}}");

    private final Map<String, String> html = new HashMap<>();     // "02" -> HTML de la plantilla
    private final Map<String, String> asuntos = new HashMap<>();  // "02" -> asunto con variables
    private final PropiedadesCorreo p;

    public Plantillas(PropiedadesCorreo p, JsonMapper json) throws IOException {
        this.p = p;
        // 1. Lee la lista de correos (archivo y asunto de cada uno)
        try (InputStream in = new ClassPathResource("plantillas/lista-de-correos.json").getInputStream()) {
            List<?> lista = json.readValue(in, List.class);
            for (Object o : lista) {
                Map<?, ?> c = (Map<?, ?>) o;
                String archivo = c.get("archivo").toString();
                String numero = archivo.substring(0, 2);
                // 2. Guarda el HTML y el asunto bajo su número ("01", "02"...)
                html.put(numero, new ClassPathResource("plantillas/" + archivo).getContentAsString(StandardCharsets.UTF_8));
                asuntos.put(numero, c.get("asunto").toString());
            }
        }
    }

    /** Arma el HTML final: reemplaza variables y apunta las imágenes a la dirección pública. */
    public String html(String numero, Map<String, String> datos) {
        String base = obtener(html, numero).replace("src=\"img/", "src=\"" + p.urlImagenes() + "/");
        return reemplazar(base, conComunes(datos), true);
    }

    /** Arma el asunto del correo (sin escapar HTML, porque el asunto es texto plano). */
    public String asunto(String numero, Map<String, String> datos) {
        return reemplazar(obtener(asuntos, numero), conComunes(datos), false);
    }

    /** Agrega los enlaces que van en todos los correos (web, redes, baja de ofertas). */
    private Map<String, String> conComunes(Map<String, String> datos) {
        Map<String, String> todo = new HashMap<>();
        String w = p.urlWeb();
        todo.put("url", w);
        todo.put("url_proteger", w + "/cuenta?seguridad=1");
        todo.put("url_baja", w + "/cuenta?ofertas=0");
        todo.put("url_preferencias", w + "/cuenta");
        for (String red : List.of("instagram", "tiktok", "facebook", "whatsapp")) todo.put("url_" + red, w);
        todo.putAll(datos);
        return todo;
    }

    /**
     * Cambia cada {{variable}} por su valor. Si escapar es true, convierte < > & " ' en texto seguro,
     * así un nombre como "<script>" se ve tal cual y no se ejecuta en el correo.
     * Excepción: las variables que terminan en _html (por ejemplo items_html) ya vienen armadas
     * y escapadas por el Procesador, así que se pegan tal cual.
     * Una variable sin valor queda vacía.
     */
    static String reemplazar(String texto, Map<String, String> datos, boolean escapar) {
        Matcher m = VARIABLE.matcher(texto);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = datos.getOrDefault(m.group(1), "");
            boolean yaArmado = m.group(1).endsWith("_html");
            m.appendReplacement(sb, Matcher.quoteReplacement(escapar && !yaArmado ? escaparHtml(v) : v));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** Convierte los caracteres especiales de HTML en su forma segura. */
    public static String escaparHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    /** Busca la plantilla; si el número no existe, es un error de programación. */
    private static String obtener(Map<String, String> m, String numero) {
        String v = m.get(numero);
        if (v == null) throw new IllegalArgumentException("No existe la plantilla " + numero);
        return v;
    }
}
