package cl.emprendulce.notificaciones.correo;

import cl.emprendulce.notificaciones.config.PropiedadesCorreo;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Manda los correos con la API de Brevo (plan gratis: 300 correos al día).
 * En modo prueba (sin llave) no manda nada: guarda cada correo como .html en una carpeta
 * para abrirlo en el navegador.
 */
@Component
public class Brevo {

    private static final Logger log = LoggerFactory.getLogger(Brevo.class);
    private final RestClient cliente;
    private final PropiedadesCorreo p;

    public Brevo(RestClient.Builder builder, PropiedadesCorreo p) {
        this.p = p;
        this.cliente = builder.baseUrl("https://api.brevo.com/v3").build();
        // Esta parte avisa al partir en qué modo quedó (sin mostrar nunca la llave)
        if (p.modoPrueba()) {
            log.info("Correos en MODO PRUEBA: falta BREVO_API_KEY, se guardan como .html en {}", p.carpetaPrueba());
        } else {
            log.info("Correos con BREVO activado. Remitente: {} <{}>. Imágenes desde: {}",
                    p.remitenteNombre(), p.remitenteCorreo(), p.urlImagenes());
        }
    }

    /** Resultado del envío: el id que entrega Brevo (o la ruta del archivo en modo prueba). */
    public record Envio(String id) {}

    /** Manda un correo y devuelve su id. Si Brevo responde con error, lanza la excepción. */
    public Envio enviar(String para, String nombre, String asunto, String html) throws Exception {
        if (p.modoPrueba()) return guardarArchivo(asunto, html);

        // Cuerpo que pide Brevo: remitente, destinatario, asunto y HTML
        Map<String, Object> cuerpo = Map.of(
                "sender", Map.of("name", p.remitenteNombre(), "email", p.remitenteCorreo()),
                "to", List.of(Map.of("email", para, "name", nombre == null ? para : nombre)),
                "subject", asunto,
                "htmlContent", html);

        // La llave va en la cabecera api-key; nunca se escribe en el log
        Map<?, ?> r = cliente.post().uri("/smtp/email")
                .header("api-key", p.brevoApiKey())
                .body(cuerpo)
                .retrieve()
                .body(Map.class);
        return new Envio(r == null ? "" : String.valueOf(r.get("messageId")));
    }

    /** Modo prueba: guarda el correo en la carpeta con la fecha y el asunto en el nombre. */
    private Envio guardarArchivo(String asunto, String html) throws Exception {
        Path carpeta = Path.of(p.carpetaPrueba());
        Files.createDirectories(carpeta);
        // Nombre del archivo solo con letras sin tilde, números y espacios (funciona en Windows y en Docker)
        String limpio = java.text.Normalizer.normalize(asunto, java.text.Normalizer.Form.NFD)
                .replaceAll("[^A-Za-z0-9 ]", "").trim();
        String nombre = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS")) + " " + limpio + ".html";
        Path archivo = carpeta.resolve(nombre);
        Files.writeString(archivo, html, StandardCharsets.UTF_8);
        log.info("Modo prueba: correo guardado en {}", archivo);
        return new Envio("prueba:" + archivo.getFileName());
    }
}
