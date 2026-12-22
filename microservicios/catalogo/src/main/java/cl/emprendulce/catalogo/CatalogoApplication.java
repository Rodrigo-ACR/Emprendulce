package cl.emprendulce.catalogo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class CatalogoApplication {
    /** Arranca el microservicio en el puerto 8082. */
    public static void main(String[] args) {
        SpringApplication.run(CatalogoApplication.class, args);
    }
}
