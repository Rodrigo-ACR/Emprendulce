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

/**
 * Corre antes de cada ruta del panel y revisa, en orden:
 * 1. Que este ingreso ya pasó los dos pasos (la marca que deja Usuarios en Redis).
 * 2. Que la cuenta sea de una pastelería activa, y cuál es.
 * Si todo está bien, deja el id de la pastelería en la petición para que el controlador lo use.
 */
@Component
public class FiltroPanel implements HandlerInterceptor {

    public static final String PASTELERIA = "pasteleriaId";
    public static final String UID = "firebaseUid";

    private final StringRedisTemplate redis;
    private final NamedParameterJdbcTemplate db;

    public FiltroPanel(StringRedisTemplate redis, NamedParameterJdbcTemplate db) {
        this.redis = redis;
        this.db = db;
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
        // 2. ¿Es dueña de una pastelería activa?
        List<UUID> ids = db.query("""
                select p.id from emprendulce.pastelerias p join emprendulce.usuarios u on u.id = p.usuario_id
                where u.firebase_uid = :uid and u.rol = 'pasteleria' and u.eliminado_en is null and p.estado <> 'suspendida'""",
                new MapSqlParameterSource("uid", token.getSubject()), (r, i) -> r.getObject("id", UUID.class));
        if (ids.isEmpty()) {
            return negar(resp, 403, "Esta parte es solo para pastelerías.");
        }
        req.setAttribute(PASTELERIA, ids.get(0));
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
