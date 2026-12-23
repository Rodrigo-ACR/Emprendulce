package cl.emprendulce.usuarios.datos;

import cl.emprendulce.usuarios.servicio.Sesiones;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/**
 * Rutas de "Mis datos". Todas piden sesión con la verificación en dos pasos al día (FiltroDosPasos),
 * y todas trabajan solo con la cuenta de quien llama.
 */
@RestController
@RequestMapping("/usuarios/yo")
public class MisDatosControlador {

    private final Sesiones sesiones;
    private final MisDatos datos;

    public MisDatosControlador(Sesiones sesiones, MisDatos datos) {
        this.sesiones = sesiones;
        this.datos = datos;
    }

    /** Mis datos: nombre, correo, RUT, celular, tipo de cuenta y desde cuándo. */
    @GetMapping("/datos")
    public MisDatos.Datos ver(@AuthenticationPrincipal Jwt token) {
        return datos.ver(sesiones.buscar(token));
    }

    /** Cambia nombre, RUT y celular (el correo no: es el de inicio de sesión). */
    @PutMapping("/datos")
    public MisDatos.Datos cambiar(@AuthenticationPrincipal Jwt token, @RequestBody MisDatos.CambioDatos c) {
        return datos.cambiar(sesiones.buscar(token), c);
    }

    /** Lo que llega para cambiar el avatar: el dibujo y sus colores cambiados ({ "#ORIGINAL": "#NUEVO" }). */
    public record CambioAvatar(String avatar, java.util.Map<String, String> colores) {}

    /** Cambia mi avatar (el ícono del perfil) y sus colores. */
    @PutMapping("/avatar")
    public MisDatos.Datos avatar(@AuthenticationPrincipal Jwt token, @RequestBody CambioAvatar c) {
        return datos.cambiarAvatar(sesiones.buscar(token), c.avatar(), c.colores());
    }

    /** Mis direcciones guardadas, la principal primero. */
    @GetMapping("/direcciones")
    public List<MisDatos.Direccion> direcciones(@AuthenticationPrincipal Jwt token) {
        return datos.direcciones(sesiones.buscar(token));
    }

    /** Guarda una dirección nueva (máximo 5). Responde 201. */
    @PostMapping("/direcciones")
    @ResponseStatus(HttpStatus.CREATED)
    public MisDatos.Direccion agregar(@AuthenticationPrincipal Jwt token, @RequestBody MisDatos.DireccionNueva d) {
        return datos.agregar(sesiones.buscar(token), d);
    }

    /** Edita una dirección mía. */
    @PutMapping("/direcciones/{id}")
    public MisDatos.Direccion editar(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @RequestBody MisDatos.DireccionNueva d) {
        return datos.editar(sesiones.buscar(token), id, d);
    }

    /** La deja como principal. */
    @PatchMapping("/direcciones/{id}/principal")
    public MisDatos.Direccion principal(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        return datos.principal(sesiones.buscar(token), id);
    }

    /** Borra (esconde) una dirección mía. Responde 204. */
    @DeleteMapping("/direcciones/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void borrar(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        datos.borrar(sesiones.buscar(token), id);
    }
}
