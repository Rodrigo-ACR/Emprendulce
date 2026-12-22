package cl.emprendulce.usuarios.servicio;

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
 * Publica eventos de seguridad en Kafka. Notificaciones los escucha y manda el correo
 * que corresponde (02 código, 03 nuevo ingreso, 15 dos pasos activada) y los guarda en MongoDB.
 * El código viaja solo dentro de la red interna de Docker; nunca se escribe en los logs.
 */
@Service
public class Eventos {

    private static final Logger log = LoggerFactory.getLogger(Eventos.class);
    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;
    private final String tema;

    public Eventos(KafkaTemplate<String, String> kafka, JsonMapper json,
                   @Value("${emprendulce.kafka.tema-seguridad}") String tema) {
        this.kafka = kafka;
        this.json = json;
        this.tema = tema;
    }

    /**
    * Arma el evento (tipo, usuario, fecha y datos) en JSON y lo manda al tema de Kafka.
    * La llave del mensaje es el id del usuario: así sus eventos llegan en orden.
    */
    public void publicar(String tipo, String usuarioId, Map<String, Object> datos) {
        Map<String, Object> evento = new LinkedHashMap<>();
        evento.put("tipo", tipo);
        evento.put("usuarioId", usuarioId);
        evento.put("fecha", Instant.now().toString());
        evento.putAll(datos);
        try {
            kafka.send(tema, usuarioId, json.writeValueAsString(evento));
        } catch (Exception e) {
            // Sin Kafka no se cae el ingreso, pero queda registrado para revisarlo.
            log.error("No se pudo publicar el evento {} del usuario {}: {}", tipo, usuarioId, e.getMessage());
        }
    }
}
