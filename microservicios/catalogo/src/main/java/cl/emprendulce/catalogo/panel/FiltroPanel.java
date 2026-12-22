package cl.emprendulce.catalogo.panel;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Corre antes de cada ruta del panel y revisa, en orden:
 * 1. Que este ingreso ya pasó los dos pasos (la marca que deja Usuarios en Redis).
 * 2. Que la cuenta sea de una pastelería (lo dice ed:persona:<uid>, que escribe Usuarios en Redis;
 *    ya no se lee la tabla de usuarios) y que esa pastelería no esté suspendida.
 * Si todo está bien, deja el id de la pastelería en la petición para que el controlador lo use.
 */
@Component
public class FiltroPanel implements HandlerInterceptor {

    public static final String PASTELERIA = "pasteleriaId";
    public static final String UID = "firebaseUid";

    private final StringRedisTemplate redis;
    private final NamedParameterJdbcTemplate db;
    private final JsonMapper json;

    public FiltroPanel(StringRedisTemplate redis, NamedParameterJdbcTemplate db, JsonMapper json) {
        this.redis = redis;
        this.db = db;
        this.json = json;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler) throws Exception {
        if (!(SecurityContextHolder.getContext().getAuthentication().getPrincipal() instanceof Jwt token)) {
            return negar(resp, 401, "Inicia sesión para continuar.");
        }
        // 1. ¿Pasó los dos pasos en este ingreso? El panel es solo de pastelerías, así que tiene que
        //    haber escrito el código o entrado desde un dispositivo de confianza ("directo" no sirve).
        String nivel = redis.opsForValue().get("ed:2fa:ok:" + token.getSubject() + ":" + token.getClaim("auth_time"));
        if (!"codigo".equals(nivel) && !"dispositivo".equals(nivel)) {
            return negar(resp, 401, "Falta la verificación en dos pasos.");
        }
        // 2a. ¿Quién es? Lo dejó Usuarios en Redis; sin eso, que vuelva a iniciar sesión
        UUID pasteleria;
        String valor = redis.opsForValue().get("ed:persona:" + token.getSubject());
        if (valor == null) {
            return negar(resp, 401, "Falta la verificación en dos pasos.");
        }
        try {
            JsonNode n = json.readTree(valor);
            if (!"pasteleria".equals(n.path("rol").asText()) || n.path("pasteleriaId").isNull()) {
                return negar(resp, 403, "Esta parte es solo para pastelerías.");
            }
            pasteleria = UUID.fromString(n.path("pasteleriaId").asText());
        } catch (IllegalArgumentException | tools.jackson.core.JacksonException e) {
            return negar(resp, 401, "Falta la verificación en dos pasos.");
        }
        // 2b. ¿Su pastelería sigue activa? (la tabla de pastelerías es de este servicio hasta que exista Tiendas)
        List<UUID> ids = db.query("select id from emprendulce.pastelerias where id = :id and estado <> 'suspendida'",
                new MapSqlParameterSource("id", pasteleria), (r, i) -> r.getObject("id", UUID.class));
        if (ids.isEmpty()) {
            return negar(resp, 403, "Esta parte es solo para pastelerías.");
        }
        req.setAttribute(PASTELERIA, pasteleria);
        req.setAttribute(UID, token.getSubject());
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
