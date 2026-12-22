package cl.emprendulce.usuarios.web;

import cl.emprendulce.usuarios.servicio.ErrorNegocio;
import cl.emprendulce.usuarios.web.Dtos.Error;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Todas las respuestas de error son {"mensaje": "..."} y nunca muestran detalles internos. */
@RestControllerAdvice
public class ManejoErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejoErrores.class);

    @ExceptionHandler(ErrorNegocio.class)
    /** Errores esperados (código malo, correo repetido...): su estado y su mensaje. */
    ResponseEntity<Error> negocio(ErrorNegocio e) {
        return ResponseEntity.status(e.getEstado()).body(new Error(e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    /** Datos que no cumplen las reglas (@NotBlank, @Pattern...): 400 con el primer mensaje. */
    ResponseEntity<Error> validacion(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .findFirst().map(f -> f.getDefaultMessage()).orElse("Datos no válidos.");
        return ResponseEntity.badRequest().body(new Error(msg));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    /** JSON mal escrito o con tipos equivocados: 400. */
    ResponseEntity<Error> ilegible(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(new Error("Datos no válidos."));
    }

    @ExceptionHandler(Exception.class)
    /** Cualquier otro error: se guarda el detalle en el log y a la persona solo se le dice que algo salió mal. */
    ResponseEntity<Error> otro(Exception e) {
        log.error("Error inesperado", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new Error("Algo salió mal. Intenta de nuevo."));
    }
}
