package cl.emprendulce.pedidos.comun;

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
 * Publica los eventos de pedidos en Kafka (tema pedidos.eventos).
 * Notificaciones los escucha para mandar los correos 05, 06 y 13.
 */
@Service
public class Eventos {

    private static final Logger log = LoggerFactory.getLogger(Eventos.class);
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String tema;

    public Eventos(KafkaTemplate<String, String> kafka, JsonMapper json, @Value("${emprendulce.kafka.tema-pedidos}") String tema) {
        this.kafka = kafka;
        this.json = json;
        this.tema = tema;
    }

    /** Arma el evento con tipo, código del pedido y fecha, y lo manda. La llave es el pedido: sus eventos llegan en orden. */
    public void publicar(String tipo, String codigo, Map<String, Object> datos) {
        Map<String, Object> e = new LinkedHashMap<>();
        e.put("tipo", tipo);
        e.put("pedido", codigo);
        e.put("fecha", Instant.now().toString());
        e.putAll(datos);
        try {
            kafka.send(tema, codigo, json.writeValueAsString(e));
        } catch (Exception ex) {
            log.error("No se pudo publicar {} del pedido {}: {}", tipo, codigo, ex.getMessage());
        }
    }
}
