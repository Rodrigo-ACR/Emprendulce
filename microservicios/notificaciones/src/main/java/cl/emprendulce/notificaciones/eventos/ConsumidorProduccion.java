package cl.emprendulce.notificaciones.eventos;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Escucha el tema produccion.eventos de Kafka (lo publica el microservicio de Producción). */
@Component
public class ConsumidorProduccion {

    private static final Logger log = LoggerFactory.getLogger(ConsumidorProduccion.class);
    private final Procesador procesador;
    private final JsonMapper json;

    public ConsumidorProduccion(Procesador procesador, JsonMapper json) {
        this.procesador = procesador;
        this.json = json;
    }

    /** Lee el JSON del evento y lo pasa al Procesador. Un mensaje que no es JSON se descarta. */
    @KafkaListener(topics = "${emprendulce.kafka.tema-produccion}")
    @SuppressWarnings("unchecked")
    public void recibir(String mensaje) {
        Map<String, Object> evento;
        try {
            evento = json.readValue(mensaje, Map.class);
        } catch (Exception e) {
            log.warn("Mensaje de producción que no es JSON, se descarta");
            return;
        }
        procesador.procesarProduccion(evento);
    }
}
