package cl.emprendulce.notificaciones.comun;

import org.springframework.http.HttpStatus;

/** Error con un mensaje que sí se le puede mostrar a la persona. */
public class ErrorNegocio extends RuntimeException {
    private final HttpStatus estado;

    public ErrorNegocio(HttpStatus estado, String mensaje) {
        super(mensaje);
        this.estado = estado;
    }

    public HttpStatus getEstado() { return estado; }
}
