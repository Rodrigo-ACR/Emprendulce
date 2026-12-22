package cl.emprendulce.postulaciones.comun;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publica los eventos de postulaciones en Kafka (tema postulaciones.eventos).
 * Notificaciones los escucha para mandar los correos 10 (recibida), 11 (aprobada) y 12 (rechazada).
 */
@Service
public class Eventos {

    private static final Logger log = LoggerFactory.getLogger(Eventos.class);
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String tema;

    public Eventos(KafkaTemplate<String, String> kafka, JsonMapper json, @Value("${emprendulce.kafka.tema-postulaciones}") String tema) {
        this.kafka = kafka;
        this.json = json;
        this.tema = tema;
    }

    /** Arma el evento con tipo, número de la postulación y fecha, y lo manda. La llave es la postulación: sus eventos llegan en orden. */
    public void publicar(String tipo, String codigo, Map<String, Object> datos) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("tipo", tipo);
        e.put("postulacion", codigo);
        e.put("fecha", Instant.now().toString());
        e.putAll(datos);
        try {
            kafka.send(tema, codigo, json.writeValueAsString(e));
        } catch (Exception ex) {
            log.error("No se pudo publicar {} de la postulación {}: {}", tipo, codigo, ex.getMessage());
        }
    }
}
