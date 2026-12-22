package cl.emprendulce.usuarios.servicio;

import cl.emprendulce.usuarios.config.PropiedadesDosPasos;
import cl.emprendulce.usuarios.dominio.Usuario;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Deja en Redis quién es cada cuenta, para que los demás microservicios no tengan que leer
 * la tabla de usuarios (paso 1 de la separación: cada servicio con su propia base).
 *
 * Clave: ed:persona:<uid de Firebase>
 * Valor: {"id": "...", "nombre": "...", "correo": "...", "rol": "cliente|pasteleria|admin", "pasteleriaId": "...|null"}
 * Dura lo mismo que una sesión verificada; se vuelve a escribir en cada inicio de sesión
 * y cada vez que cambia algo de la cuenta (por ejemplo, cuando aprueban su postulación).
 */
@Service
public class Personas {

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final PropiedadesDosPasos p;

    public Personas(StringRedisTemplate redis, JsonMapper json, PropiedadesDosPasos p) {
        this.redis = redis;
        this.json = json;
        this.p = p;
    }

    /** Nombre de la clave de una cuenta. */
    public static String clave(String firebaseUid) {
        return "ed:persona:" + firebaseUid;
    }

    /** Escribe (o reescribe) los datos de la cuenta en Redis. Solo datos públicos de la sesión: nada de teléfono ni RUT. */
    public void publicar(Usuario u) {
        // Esta parte arma el JSON con lo mínimo que necesitan los otros servicios para decidir permisos
        Map<String, Object> persona = new LinkedHashMap<>();
        persona.put("id", u.getId().toString());
        persona.put("nombre", u.getNombre());
        persona.put("correo", u.getCorreo());
        persona.put("rol", u.getRol().name());
        persona.put("pasteleriaId", u.getPasteleriaId() == null ? null : u.getPasteleriaId().toString());
        // En esta parte lo guarda con el mismo vencimiento que la marca de sesión verificada
        redis.opsForValue().set(clave(u.getFirebaseUid()), json.writeValueAsString(persona), p.sesionVerificada());
    }

    /** Borra los datos de una cuenta (por ejemplo, si se elimina): ningún servicio la reconoce más. */
    public void borrar(String firebaseUid) {
        redis.delete(clave(firebaseUid));
    }
}
