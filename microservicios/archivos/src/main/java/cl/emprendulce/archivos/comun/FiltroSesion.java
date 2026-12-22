package cl.emprendulce.archivos.comun;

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
 * Corre antes de cada ruta que sube o borra fotos:
 * 1. Revisa que este ingreso esté verificado (la marca que deja Usuarios en Redis al iniciar sesión,
 *    con o sin código según la cuenta).
 * 2. Busca a la persona en la base y la deja en la petición (Persona) para que el resto la use.
 */
@Component
public class FiltroSesion implements HandlerInterceptor {

    private final StringRedisTemplate redis;
    private final NamedParameterJdbcTemplate db;

    public FiltroSesion(StringRedisTemplate redis, NamedParameterJdbcTemplate db) {
        this.redis = redis;
        this.db = db;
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
        // 2. ¿Quién es? (y su pastelería, si tiene)
        List<Persona> p = db.query("""
                select u.id, u.nombre, u.correo, u.rol::text rol, pa.id pasteleria
                from emprendulce.usuarios u left join emprendulce.pastelerias pa on pa.usuario_id = u.id
                where u.firebase_uid = :uid and u.eliminado_en is null""",
                new MapSqlParameterSource("uid", token.getSubject()),
                (r, i) -> new Persona(r.getObject("id", UUID.class), r.getString("nombre"), r.getString("correo"),
                        r.getString("rol"), r.getObject("pasteleria", UUID.class)));
        if (p.isEmpty()) return negar(resp, 404, "Completa tu registro para continuar.");
        // 3. Pastelerías y admin siempre necesitan el código: una marca "directo" (de cuando era clienta) no sirve
        if (requiereCodigo(p.get(0).rol()) && !pasoSegundoPaso(nivel)) {
            return negar(resp, 401, "Falta la verificación en dos pasos.");
        }
        req.setAttribute(Persona.ATRIBUTO, p.get(0));
        return true;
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
