package cl.emprendulce.catalogo.cuenta;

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
 * Corre antes de las rutas de la cuenta (por ahora, favoritos). Revisa:
 * 1. Que este ingreso esté verificado (la marca que deja Usuarios en Redis; para una clienta sin dos pasos es "directo").
 * 2. Quién es (ed:persona:<uid>, que escribe Usuarios en Redis) y deja su id en la petición.
 */
@Component
public class FiltroCuenta implements HandlerInterceptor {

    public static final String USUARIO = "usuarioId";

    private final StringRedisTemplate redis;
    private final JsonMapper json;

    public FiltroCuenta(StringRedisTemplate redis, JsonMapper json) {
        this.redis = redis;
        this.json = json;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws Exception {
        if (!(SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof Jwt token)) {
            return negar(resp, 401, "Inicia sesión para continuar.");
        }
        // 1. Ingreso verificado (cualquier nivel: directo, código o dispositivo de confianza)
        String nivel = redis.opsForValue().get("ed:2fa:ok:" + token.getSubject() + ":" + token.getClaim("auth_time"));
        if (nivel == null) return negar(resp, 401, "Inicia sesión para continuar.");
        // 2. Quién es
        String valor = redis.opsForValue().get("ed:persona:" + token.getSubject());
        if (valor == null) return negar(resp, 401, "Inicia sesión para continuar.");
        try {
            JsonNode n = json.readTree(valor);
            req.setAttribute(USUARIO, UUID.fromString(n.path("id").asText()));
        } catch (IllegalArgumentException | tools.jackson.core.JacksonException e) {
            return negar(resp, 401, "Inicia sesión para continuar.");
        }
        return true;
    }

    /** Responde el error en JSON y corta la petición. */
    private static boolean negar(HttpServletResponse resp, int estado, String mensaje) throws Exception {
        resp.setStatus(estado);
        resp.setContentType("application/json;charset=UTF-8");
        resp.getWriter().write("{\"mensaje\":\"" + mensaje + "\"}");
        return false;
    }
}
