package cl.emprendulce.pedidos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling   // para la tarea que cancela los pedidos no aceptados a los 15 minutos
public class PedidosApplication {
    /** Arranca el microservicio en el puerto 8083. */
    public static void main(String[] args) {
        SpringApplication.run(PedidosApplication.class, args);
    }
}
