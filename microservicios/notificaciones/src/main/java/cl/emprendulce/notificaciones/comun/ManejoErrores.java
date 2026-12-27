package cl.emprendulce.notificaciones.comun;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Todas las respuestas de error son {"mensaje": "..."}, sin detalles internos. */
@RestControllerAdvice
public class ManejoErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejoErrores.class);

    /** Errores esperados (reseña que no existe, estado que no corresponde...): su estado y su mensaje. */
    @ExceptionHandler(ErrorNegocio.class)
    ResponseEntity<Map<String, String>> negocio(ErrorNegocio e) {
        return ResponseEntity.status(e.getEstado()).body(Map.of("mensaje", e.getMessage()));
    }

    /** Datos que no cumplen las reglas: 400 con el primer mensaje. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, String>> validacion(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst().map(f -> f.getDefaultMessage()).orElse("Datos no válidos.");
        return ResponseEntity.badRequest().body(Map.of("mensaje", msg));
    }

    /** JSON mal escrito o un id que no es UUID: 400. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<Map<String, String>> ilegible(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("mensaje", "Datos no válidos."));
    }

    /** Cualquier otro error: detalle al log, mensaje general a la persona. */
    /** Una dirección que no existe (por ejemplo, un producto con un nombre corto inventado): 404, no 500. */
    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    ResponseEntity<Map<String, String>> noExiste(org.springframework.web.servlet.resource.NoResourceFoundException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("mensaje", "Eso no existe."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, String>> otro(Exception e) {
        log.error("Error inesperado", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("mensaje", "Algo salió mal. Intenta de nuevo."));
    }
}
