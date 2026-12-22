package cl.emprendulce.archivos;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Microservicio de Archivos: recibe, revisa, guarda y entrega las fotos de productos y pastelerías. */
@SpringBootApplication
public class ArchivosApplication {
    public static void main(String[] args) {
        SpringApplication.run(ArchivosApplication.class, args);
    }
}
