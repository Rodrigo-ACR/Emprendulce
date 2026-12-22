package cl.emprendulce.usuarios.eventos;

import cl.emprendulce.usuarios.dominio.Rol;
import cl.emprendulce.usuarios.repositorio.UsuarioRepositorio;
import cl.emprendulce.usuarios.servicio.CodigoDosPasos;
import cl.emprendulce.usuarios.servicio.Personas;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Escucha las postulaciones (tema postulaciones.eventos).
 * Cuando aprueban una, la cuenta pasa a ser pastelería AQUÍ, en Usuarios, que es el dueño de esa tabla:
 * Postulaciones ya no escribe en la tabla de usuarios (cada servicio con sus datos).
 */
@Component
public class ConsumidorPostulaciones {

    private static final Logger log = LoggerFactory.getLogger(ConsumidorPostulaciones.class);
    private final UsuarioRepositorio usuarios;
    private final Personas personas;
    private final CodigoDosPasos codigos;
    private final JsonMapper json;

    public ConsumidorPostulaciones(UsuarioRepositorio usuarios, Personas personas, CodigoDosPasos codigos, JsonMapper json) {
        this.usuarios = usuarios;
        this.personas = personas;
        this.codigos = codigos;
        this.json = json;
    }

    @KafkaListener(topics = "${emprendulce.kafka.tema-postulaciones}", groupId = "usuarios")
    public void recibir(String mensaje) {
        procesar(mensaje);
    }

    /**
     * Procesa un evento de postulaciones. Solo le importa POSTULACION_APROBADA:
     * 1. Busca la cuenta por usuarioId.
     * 2. Le pone rol pastelería y anota su pastelería (el trigger de la base activa los dos pasos).
     * 3. Actualiza sus datos en Redis, para que los demás servicios la vean como pastelería.
     * 4. Corta sus sesiones de clienta: para entrar al panel tiene que poner el código (auditoría, hallazgo 5).
     * Si el evento llega dos veces, el resultado es el mismo (no hace nada distinto la segunda vez).
     */
    @Transactional
    public void procesar(String mensaje) {
        JsonNode e;
        try {
            e = json.readTree(mensaje);
        } catch (Exception ex) {
            log.error("Evento de postulaciones ilegible: {}", ex.getMessage());
            return;
        }
        if (!"POSTULACION_APROBADA".equals(e.path("tipo").asText())) return;
        String usuarioId = e.path("usuarioId").asText(null);
        String pasteleriaId = e.path("pasteleriaId").asText(null);
        if (usuarioId == null || pasteleriaId == null) {
            log.error("POSTULACION_APROBADA sin usuarioId o pasteleriaId: {}", e.path("postulacion").asText());
            return;
        }
        // 1 y 2. La cuenta pasa a pastelería con su pastelería anotada
        usuarios.findById(UUID.fromString(usuarioId)).ifPresentOrElse(u -> {
            u.setRol(Rol.pasteleria);
            u.setPasteleriaId(UUID.fromString(pasteleriaId));
            usuarios.saveAndFlush(u);
            // 3. Redis al día: los servicios la ven como pastelería
            personas.publicar(u);
            // 4. Fuera las sesiones de clienta
            codigos.cerrarMarcasDe(u.getFirebaseUid());
            log.info("Cuenta {} ahora es pastelería ({})", usuarioId, pasteleriaId);
        }, () -> log.error("POSTULACION_APROBADA de una cuenta que no existe: {}", usuarioId));
    }
}
