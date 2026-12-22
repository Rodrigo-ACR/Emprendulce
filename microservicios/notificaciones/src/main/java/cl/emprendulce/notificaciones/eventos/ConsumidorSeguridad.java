package cl.emprendulce.notificaciones.eventos;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Escucha el tema seguridad.eventos de Kafka (lo publica el microservicio de Usuarios). */
@Component
public class ConsumidorSeguridad {

    private static final Logger log = LoggerFactory.getLogger(ConsumidorSeguridad.class);
    private final Procesador procesador;
    private final JsonMapper json;

    public ConsumidorSeguridad(Procesador procesador, JsonMapper json) {
        this.procesador = procesador;
        this.json = json;
    }

    /**
     * Llega cada mensaje como texto JSON. Si no se puede leer, se descarta (reintentar no lo arreglaría).
     * Si se lee bien, pasa al Procesador.
     */
    @KafkaListener(topics = "${emprendulce.kafka.tema-seguridad}")
    @SuppressWarnings("unchecked")
    public void recibir(String mensaje) throws Exception {
        Map<String, Object> evento;
        try {
            evento = json.readValue(mensaje, Map.class);
        } catch (Exception e) {
            log.warn("Mensaje que no es JSON, se descarta");
            return;
        }
        procesador.procesar(evento);
    }
}
