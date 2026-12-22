package cl.emprendulce.usuarios.web;

import cl.emprendulce.usuarios.servicio.Sesiones;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Corta cualquier ruta protegida si este ingreso todavía no pasó los dos pasos. */
@Component
public class FiltroDosPasos implements HandlerInterceptor {

    private final Sesiones sesiones;

    public FiltroDosPasos(Sesiones sesiones) {
        this.sesiones = sesiones;
    }

    @Override
    /**
    * Corre antes de cada ruta protegida. Deja pasar si el ingreso ya está verificado como pide su cuenta:
    * si la cuenta pide código, una marca "directo" (de cuando era clienta) no sirve.
    * Si no, responde 401 con el mensaje "Falta la verificación en dos pasos.".
    */
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws Exception {
        if (SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof Jwt token
                && sesiones.verificada(token)) {
            return true;
        }
        resp.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write("{\"mensaje\":\"Falta la verificación en dos pasos.\"}");
        return false;
    }
}
