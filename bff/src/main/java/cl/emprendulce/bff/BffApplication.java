package cl.emprendulce.bff;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * BFF (backend para el frontend): la ÚNICA puerta que usa la web.
 * - Reenvía /api/... a cada microservicio (rutas en application.yml), revisando antes el token y el límite de peticiones.
 * - Tiene rutas propias en /api/bff/... que juntan datos de varios microservicios para una pantalla (paquete agregados).
 * Los microservicios no se exponen afuera: solo el BFF los puede llamar dentro de la red de Docker.
 */
@SpringBootApplication
public class BffApplication {
    /** Arranca el BFF en el puerto 8080. */
    public static void main(String[] args) {
        SpringApplication.run(BffApplication.class, args);
    }
}
