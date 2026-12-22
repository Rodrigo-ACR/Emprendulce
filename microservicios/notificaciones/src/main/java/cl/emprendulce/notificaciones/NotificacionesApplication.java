package cl.emprendulce.notificaciones;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class NotificacionesApplication {
    /** Arranca el microservicio en el puerto 8085. */
    public static void main(String[] args) {
        SpringApplication.run(NotificacionesApplication.class, args);
    }
}
