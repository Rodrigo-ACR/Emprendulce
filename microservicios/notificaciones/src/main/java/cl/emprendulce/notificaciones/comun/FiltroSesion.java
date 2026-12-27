package cl.emprendulce.notificaciones.comun;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Corre antes de cada ruta de avisos (/notificaciones/**):
 * 1. Revisa que este ingreso esté verificado (la marca que deja Usuarios en Redis al iniciar sesión,
 *    con o sin código según la cuenta).
 * 2. Lee quién es la persona desde Redis (ed:persona:<uid>, lo escribe Usuarios) y la deja en la petición.
 *    Ya no lee la tabla de usuarios: cada microservicio tiene su propia base.
 */
@Component
public class FiltroSesion implements HandlerInterceptor {

    private final StringRedisTemplate redis;
    private final JsonMapper json;

    public FiltroSesion(StringRedisTemplate redis, JsonMapper json) {
        this.redis = redis;
        this.json = json;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws Exception {
        if (!(SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof Jwt token)) {
            return negar(resp, 401, "Inicia sesión para continuar.");
        }
        // 1. ¿Este ingreso pasó por Usuarios? La marca dice cómo entró: "codigo", "dispositivo" o "directo"
        String nivel = redis.opsForValue().get("ed:2fa:ok:" + token.getSubject() + ":" + token.getClaim("auth_time"));
        if (nivel == null) {
            return negar(resp, 401, "Falta la verificación en dos pasos.");
        }
        // 2. ¿Quién es? Usuarios dejó sus datos en Redis al iniciar sesión; si no están, que vuelva a entrar
        Persona p = leerPersona(token.getSubject());
        if (p == null) {
            return negar(resp, 401, "Falta la verificación en dos pasos.");
        }
        // 3. Pastelerías y admin siempre necesitan el código: una marca "directo" (de cuando era clienta) no sirve
        if (requiereCodigo(p.rol()) && !pasoSegundoPaso(nivel)) {
            return negar(resp, 401, "Falta la verificación en dos pasos.");
        }
        req.setAttribute(Persona.ATRIBUTO, p);
        return true;
    }

    /**
     * Lee ed:persona:<uid> y lo convierte en Persona.
     * Devuelve null si no existe o está dañado (en ese caso se niega el paso, nunca se adivina).
     */
    Persona leerPersona(String uid) {
        String valor = redis.opsForValue().get("ed:persona:" + uid);
        if (valor == null) return null;
        try {
            // Esta parte saca cada campo del JSON; pasteleriaId puede venir null (clientas y admin)
            JsonNode n = json.readTree(valor);
            String pa = n.path("pasteleriaId").isNull() ? null : n.path("pasteleriaId").asText(null);
            return new Persona(UUID.fromString(n.path("id").asText()), n.path("nombre").asText(null),
                    n.path("correo").asText(null), n.path("rol").asText(null), pa == null ? null : UUID.fromString(pa));
        } catch (Exception e) {
            return null;
        }
    }

    /** Roles que siempre entran con código de dos pasos. */
    static boolean requiereCodigo(String rol) {
        return "pasteleria".equals(rol) || "admin".equals(rol);
    }

    /** true si el ingreso escribió el código o entró desde un dispositivo de confianza. */
    static boolean pasoSegundoPaso(String nivel) {
        return "codigo".equals(nivel) || "dispositivo".equals(nivel);
    }

    /** Responde el error en JSON y corta la petición. */
    private static boolean negar(HttpServletResponse resp, int estado, String mensaje) throws Exception {
        resp.setStatus(estado);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write("{\"mensaje\":\"" + mensaje + "\"}");
        return false;
    }
}
