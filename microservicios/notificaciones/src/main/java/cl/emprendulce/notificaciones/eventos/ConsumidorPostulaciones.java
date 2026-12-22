package cl.emprendulce.notificaciones.eventos;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Escucha el tema postulaciones.eventos de Kafka (lo publica el microservicio de Postulaciones). */
@Component
public class ConsumidorPostulaciones {

    private static final Logger log = LoggerFactory.getLogger(ConsumidorPostulaciones.class);
    private final Procesador procesador;
    private final JsonMapper json;

    public ConsumidorPostulaciones(Procesador procesador, JsonMapper json) {
        this.procesador = procesador;
        this.json = json;
    }

    /** Lee el JSON del evento y lo pasa al Procesador. Un mensaje que no es JSON se descarta. */
    @KafkaListener(topics = "${emprendulce.kafka.tema-postulaciones}")
    @SuppressWarnings("unchecked")
    public void recibir(String mensaje) throws Exception {
        Map<String, Object> evento;
        try {
            evento = json.readValue(mensaje, Map.class);
        } catch (Exception e) {
            log.warn("Mensaje de postulaciones que no es JSON, se descarta");
            return;
        }
        procesador.procesarPostulacion(evento);
    }
}
