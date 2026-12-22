package cl.emprendulce.notificaciones.registro;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

/**
 * Guarda en MongoDB lo que pasó, en las colecciones que creó "01 colecciones.js":
 * - correos_enviados: cada correo (con el destinatario enmascarado)
 * - eventos_seguridad: códigos pedidos, fallidos, bloqueos, dispositivos nuevos...
 * Los campos y valores calzan con los validadores de esas colecciones.
 */
@Component
public class Bitacora {

    private static final Logger log = LoggerFactory.getLogger(Bitacora.class);
    private final MongoTemplate mongo;

    public Bitacora(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /** Registra un correo: plantilla ("02-codigo"), estado ("enviado" o "fallido") e id de Brevo. */
    public void correo(String usuarioId, String para, String plantilla, String estado, String idBrevo) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("para", ocultar(para));
        d.put("usuario_id", usuarioId);
        d.put("plantilla", plantilla);
        d.put("estado", estado);
        if (idBrevo != null) d.put("id_brevo", idBrevo);
        d.put("creado_en", Instant.now());
        guardar("correos_enviados", d);
    }

    /** Registra un evento de seguridad (evento en minúsculas, como pide el validador). */
    public void seguridad(String usuarioId, String evento, String dispositivo) {
        Map<String, Object> d = new LinkedHashMap<>();
        d.put("usuario_id", usuarioId);
        d.put("evento", evento);
        if (dispositivo != null) d.put("dispositivo", dispositivo);
        d.put("creado_en", Instant.now());
        guardar("eventos_seguridad", d);
    }

    /** Inserta el documento. Si MongoDB falla, lo anota en el log pero no corta el envío del correo. */
    private void guardar(String coleccion, Map<String, Object> d) {
        try {
            mongo.insert(new Document(d), coleccion);
        } catch (Exception e) {
            log.error("No se pudo guardar en {}: {}", coleccion, e.getMessage());
        }
    }

    /** camila@gmail.com -> ca****@gmail.com */
    public static String ocultar(String correo) {
        if (correo == null) return "****";
        int a = correo.indexOf('@');
        if (a < 1) return "****";
        return correo.substring(0, Math.min(2, a)) + "****" + correo.substring(a);
    }
}
