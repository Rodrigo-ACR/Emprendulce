package cl.emprendulce.postulaciones;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Microservicio de Postulaciones: las pastelerías postulan y el súper admin las aprueba o rechaza. */
@SpringBootApplication
public class PostulacionesApplication {
    public static void main(String[] args) {
        SpringApplication.run(PostulacionesApplication.class, args);
    }
}
