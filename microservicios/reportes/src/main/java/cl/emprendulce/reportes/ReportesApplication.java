package cl.emprendulce.reportes;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Microservicio de Reportes: todo lo que ve y modera el súper admin (cifras, pastelerías, comisiones y reseñas). */
@SpringBootApplication
public class ReportesApplication {
    public static void main(String[] args) {
        SpringApplication.run(ReportesApplication.class, args);
    }
}
