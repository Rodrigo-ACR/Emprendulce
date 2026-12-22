package cl.emprendulce.usuarios.web;

import cl.emprendulce.usuarios.servicio.CodigoDosPasos;
import cl.emprendulce.usuarios.servicio.Sesiones;
import cl.emprendulce.usuarios.web.Dtos.*;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/usuarios")
public class UsuarioControlador {

    static final String COOKIE = "ed_disp";
    private final Sesiones sesiones;
    private final CodigoDosPasos codigos;

    public UsuarioControlador(Sesiones sesiones, CodigoDosPasos codigos) {
        this.codigos = codigos;
        this.sesiones = sesiones;
    }

    /** Quién soy y si este ingreso ya pasó los dos pasos. */
    @GetMapping("/yo")
    public UsuarioVista yo(@AuthenticationPrincipal Jwt token) {
        return UsuarioVista.de(sesiones.buscar(token), sesiones.verificada(token));
    }

    /** Crea el perfil de una clienta. Responde 201 con sus datos. */
    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioVista registro(@AuthenticationPrincipal Jwt token, @Valid @RequestBody Registro r) {
        return UsuarioVista.de(sesiones.registrar(token, r.nombre(), r.telefono(), r.ofertas()), false);
    }

    /** Después de la contraseña: dice si pide código. Lee la cookie del dispositivo y el navegador (User-Agent). */
    @PostMapping("/sesion")
    public RespuestaSesion sesion(@AuthenticationPrincipal Jwt token,
                                  @CookieValue(name = COOKIE, required = false) String disp,
                                  @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String agente) {
        var r = sesiones.iniciar(token, disp, agente);
        return new RespuestaSesion(r.pideCodigo(), r.correoOculto(),
                r.usuario() == null ? null : UsuarioVista.de(r.usuario(), true));
    }

    /** Pide otro código. Responde 204 (sin contenido). */
    @PostMapping("/dos-pasos/reenviar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reenviar(@AuthenticationPrincipal Jwt token,
                         @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String agente) {
        sesiones.reenviar(token, agente);
    }

    /**
    * Revisa el código. Si pidió confiar en el dispositivo, deja la cookie ed_disp:
    * HttpOnly (JavaScript no la puede leer), Secure (solo HTTPS), SameSite=Strict y 30 días.
    */
    @PostMapping("/dos-pasos/verificar")
    public RespuestaVerificar verificar(@AuthenticationPrincipal Jwt token, @Valid @RequestBody Verificar v,
                                        @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String agente,
                                        HttpServletResponse resp) {
        String cookie = sesiones.verificar(token, v.codigo(), v.confiar(), agente);
        if (cookie != null) {
            resp.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, cookie)
                    .httpOnly(true).secure(true).sameSite("Strict")
                    .path("/api/usuarios").maxAge(Duration.ofDays(30)).build().toString());
        }
        return new RespuestaVerificar(UsuarioVista.de(sesiones.buscar(token), true));
    }

    /** Activa o apaga los dos pasos (pide haber pasado los dos pasos). */
    @PatchMapping("/yo/dos-pasos")
    public UsuarioVista cambiarDosPasos(@AuthenticationPrincipal Jwt token, @Valid @RequestBody CambiarDosPasos c) {
        return UsuarioVista.de(sesiones.cambiarDosPasos(token, c.activa()), true);
    }

    /** Cierra las sesiones de confianza y borra la cookie de este navegador. */
    @PostMapping("/yo/cerrar-sesiones")
    public Map<String, Integer> cerrarSesiones(@AuthenticationPrincipal Jwt token, HttpServletResponse resp) {
        resp.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, "").path("/api/usuarios").maxAge(0).build().toString());
        return Map.of("cerradas", sesiones.cerrarOtrasSesiones(token));
    }

    /**
     * Salir: cierra este ingreso también en el servidor (no solo en el navegador).
     * Después de esto, el token de este ingreso ya no sirve en ningún microservicio.
     */
    @PostMapping("/salir")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void salir(@AuthenticationPrincipal Jwt token) {
        codigos.cerrarIngreso(token.getSubject(), token.getClaim("auth_time"));
    }
}
