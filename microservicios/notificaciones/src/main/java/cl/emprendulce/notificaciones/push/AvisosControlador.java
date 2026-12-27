package cl.emprendulce.notificaciones.push;

import cl.emprendulce.notificaciones.comun.Persona;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Rutas de avisos (el BFF las publica como /api/notificaciones/**).
 * Todas piden sesión con la verificación hecha (FiltroSesion); cada persona solo ve y toca lo suyo.
 */
@RestController
@RequestMapping("/notificaciones")
public class AvisosControlador {

    private final Avisos avisos;

    public AvisosControlador(Avisos avisos) {
        this.avisos = avisos;
    }

    /** El token de FCM del celular (letras, números y : _ -) y el modelo, opcional. */
    public record Dispositivo(@NotBlank @Size(min = 20, max = 4096) @Pattern(regexp = "^[A-Za-z0-9:_\\-]+$", message = "Token no válido.") String token,
                              @Size(max = 80) String modelo) {}

    /** Registra o renueva el celular para recibir avisos. */
    @PostMapping("/dispositivos")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void registrar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @Valid @RequestBody Dispositivo d) {
        avisos.registrar(p.id().toString(), d.token(), d.modelo());
    }

    /** Quita el celular (al cerrar sesión). */
    @PostMapping("/dispositivos/quitar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @Valid @RequestBody Dispositivo d) {
        avisos.quitar(p.id().toString(), d.token());
    }

    /** Los últimos 50 avisos y cuántos no ha leído. */
    @GetMapping("/avisos")
    public Map<String, Object> historial(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        String id = p.id().toString();
        List<Avisos.Aviso> lista = avisos.historial(id);
        return Map.of("avisos", lista, "sinLeer", avisos.sinLeer(id));
    }

    /** Marca todos como leídos (al abrir la pantalla de avisos). */
    @PostMapping("/avisos/leidas")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leidas(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        avisos.marcarLeidas(p.id().toString());
    }
}
