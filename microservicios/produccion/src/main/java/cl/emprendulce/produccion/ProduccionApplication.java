package cl.emprendulce.produccion;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Microservicio de Producción: lo que vive solo en la app de las pastelerías.
 * - Producción del día: qué hornear hoy, con una sugerencia según las ventas de los mismos días anteriores.
 * - Merma Cero: lo que sobró se arma en packs sorpresa con descuento (así no se bota comida).
 */
@SpringBootApplication
public class ProduccionApplication {
    public static void main(String[] args) {
        SpringApplication.run(ProduccionApplication.class, args);
    }
}
