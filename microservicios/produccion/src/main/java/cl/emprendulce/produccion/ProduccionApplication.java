package cl.emprendulce.produccion;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Microservicio de Producción: lo que vive solo en la app de las pastelerías.
 * - Producción del día: qué hornear hoy, con una sugerencia según las ventas de los mismos días anteriores.
 * - Merma Cero: lo que sobró se arma en packs sorpresa con descuento (así no se bota comida).
 * - Ganancias e Inventario, y el resumen de la mañana que llega al celular.
 */
@SpringBootApplication
@EnableScheduling   // para el resumen de las 8:00
public class ProduccionApplication {
    public static void main(String[] args) {
        SpringApplication.run(ProduccionApplication.class, args);
    }
}
