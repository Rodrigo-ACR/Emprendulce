package cl.emprendulce.produccion.comun;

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
 * Publica los eventos de producción en Kafka (tema produccion.eventos).
 * Notificaciones los escucha y manda el aviso al celular de la pastelería.
 * Si Kafka no responde, lo anota en el log y sigue: un aviso nunca traba lo que la pastelería está haciendo.
 */
@Service
public class Eventos {

    private static final Logger log = LoggerFactory.getLogger(Eventos.class);
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String tema;

    public Eventos(KafkaTemplate<String, String> kafka, JsonMapper json, @Value("${emprendulce.kafka.tema-produccion}") String tema) {
        this.kafka = kafka;
        this.json = json;
        this.tema = tema;
    }

    /** Arma el evento con tipo, usuario y fecha, y lo manda. La llave es el usuario: sus avisos llegan en orden. */
    public void publicar(String tipo, String usuarioId, Map<String, Object> datos) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("tipo", tipo);
        e.put("usuarioId", usuarioId);
        e.put("fecha", Instant.now().toString());
        e.putAll(datos);
        try {
            kafka.send(tema, usuarioId, json.writeValueAsString(e));
        } catch (Exception ex) {
            log.error("No se pudo publicar {}: {}", tipo, ex.getMessage());
        }
    }
}
