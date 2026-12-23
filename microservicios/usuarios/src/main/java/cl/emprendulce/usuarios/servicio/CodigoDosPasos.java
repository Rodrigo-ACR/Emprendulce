package cl.emprendulce.usuarios.servicio;

import cl.emprendulce.usuarios.config.PropiedadesDosPasos;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Códigos de 6 números guardados en Redis (claves de "claves de redis.md").
 * Nunca se guarda el código: solo su HMAC-SHA256 con CODIGO_SECRETO.
 */
@Service
public class CodigoDosPasos {

    private static final SecureRandom AZAR = new SecureRandom();

    private final StringRedisTemplate redis;
    private final PropiedadesDosPasos p;

    public CodigoDosPasos(StringRedisTemplate redis, PropiedadesDosPasos p) {
        this.redis = redis;
        this.p = p;
    }

    // ----- Nombres de las claves en Redis -----
    // codigo: hash del código e intentos | reenvio: espera de 30 s | bloqueo: 15 min
    // envios: cuántos códigos pidió en la hora | ok: este ingreso ya pasó los dos pasos
    private static String kCodigo(String id) { return "ed:2fa:codigo:" + id; }
    private static String kReenvio(String id) { return "ed:2fa:reenvio:" + id; }
    private static String kBloqueo(String id) { return "ed:2fa:bloqueo:" + id; }
    private static String kEnvios(String id) { return "ed:2fa:envios:" + id; }
    private static String kVerificada(String uid, Object authTime) { return "ed:2fa:ok:" + uid + ":" + authTime; }

    /** Crea un código nuevo y devuelve los 6 números para mandarlos por correo. */
    public String generar(String usuarioId) {
        // 1. Si está bloqueado, no se genera nada.
        // 2. Revisa que hayan pasado 30 segundos desde el último y que no pase de 5 por hora.
        revisarBloqueo(usuarioId);
        Boolean libre = redis.opsForValue().setIfAbsent(kReenvio(usuarioId), "1", p.esperaReenvio());
        if (!Boolean.TRUE.equals(libre)) {
            throw new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "Espera unos segundos antes de pedir otro código.");
        }
        Long envios = redis.opsForValue().increment(kEnvios(usuarioId));
        if (envios != null && envios == 1) redis.expire(kEnvios(usuarioId), java.time.Duration.ofHours(1));
        if (envios != null && envios > p.enviosPorHora()) {
            throw new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "Pediste muchos códigos. Intenta en una hora.");
        }

        // 3. Genera 6 números al azar (SecureRandom) y guarda en Redis SOLO su hash y los intentos.
        //    La clave se borra sola a los 10 minutos.
        String codigo = String.format("%06d", AZAR.nextInt(1_000_000));
        redis.opsForHash().putAll(kCodigo(usuarioId), Map.of(
                "hash", hmac(usuarioId, codigo),
                "intentos", String.valueOf(p.intentos())));
        redis.expire(kCodigo(usuarioId), p.duracionCodigo());
        return codigo;
    }

    /**
     * Script de Redis que revisa el código en UNA sola operación (nadie puede meterse entre medio).
     * Primero descuenta el intento y recién después compara, así mandar muchas peticiones
     * al mismo tiempo no da más de 5 intentos.
     * KEYS[1] = código, KEYS[2] = bloqueo | ARGV[1] = hash escrito, ARGV[2] = bloqueo en milisegundos
     * Responde: 100 calzó, -2 vencido, -1 bloqueado (se acabaron los intentos), n > 0 intentos que quedan.
     */
    private static final DefaultRedisScript<Long> REVISAR = new DefaultRedisScript<>("""
            local guardado = redis.call('HGET', KEYS[1], 'hash')
            if not guardado then return -2 end
            local quedan = redis.call('HINCRBY', KEYS[1], 'intentos', -1)
            if quedan < 0 then
              redis.call('DEL', KEYS[1])
              redis.call('SET', KEYS[2], '1', 'PX', ARGV[2])
              return -1
            end
            if guardado == ARGV[1] then
              redis.call('DEL', KEYS[1])
              return 100
            end
            if quedan == 0 then
              redis.call('DEL', KEYS[1])
              redis.call('SET', KEYS[2], '1', 'PX', ARGV[2])
              return -1
            end
            return quedan
            """, Long.class);

    /** Revisa el código. Si calza lo borra (un solo uso); si no, descuenta un intento. */
    public void verificar(String usuarioId, String codigo) {
        revisarBloqueo(usuarioId);
        // 1. Un código mal escrito igual gasta un intento (se compara contra un hash que nunca calza)
        String escrito = codigo != null && codigo.matches("\\d{6}") ? hmac(usuarioId, codigo) : "formato-invalido";
        // 2. Descuenta y compara en Redis, todo junto
        Long r = redis.execute(REVISAR, List.of(kCodigo(usuarioId), kBloqueo(usuarioId)),
                escrito, String.valueOf(p.bloqueo().toMillis()));
        long res = r == null ? -2 : r;
        // 3. Según la respuesta: entra, venció, bloqueado o le quedan intentos
        if (res == 100) return;
        if (res == -2) throw new ErrorNegocio(HttpStatus.GONE, "El código venció. Pide uno nuevo.");
        if (res == -1) {
            throw new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS,
                    "Bloqueamos el ingreso por 15 minutos. Te mandamos un correo de aviso.");
        }
        throw new ErrorNegocio(HttpStatus.UNAUTHORIZED, "Código incorrecto. Te quedan " + res + " intentos.");
    }

    /** true si falló 5 veces y todavía no pasan los 15 minutos. */
    public boolean estaBloqueado(String usuarioId) {
        return Boolean.TRUE.equals(redis.hasKey(kBloqueo(usuarioId)));
    }

    // ----- Marcas de sesión -----
    // ed:2fa:ok:<uid>:<auth_time> guarda CÓMO entró ese ingreso:
    //   "codigo"     escribió el código de dos pasos
    //   "dispositivo" entró desde un dispositivo de confianza (ya había puesto el código antes)
    //   "directo"    su cuenta no pide código (clientas sin dos pasos)
    // ed:2fa:ingresos:<uid> es la lista de los auth_time de esa cuenta, para poder cortarlos todos.
    public static final String CON_CODIGO = "codigo";
    public static final String DISPOSITIVO = "dispositivo";
    public static final String DIRECTO = "directo";
    private static String kIngresos(String uid) { return "ed:2fa:ingresos:" + uid; }
    private static String kSalida(String uid, Object authTime) { return "ed:salida:" + uid + ":" + authTime; }

    /** Marca que este ingreso (uid + auth_time) ya pasó por Usuarios, y cómo. */
    public void marcarVerificada(String uid, Object authTime, String nivel) {
        redis.opsForValue().set(kVerificada(uid, authTime), nivel, p.sesionVerificada());
        // En esta parte lo suma a la lista de ingresos de la cuenta (dura lo mismo que las marcas)
        redis.opsForSet().add(kIngresos(uid), String.valueOf(authTime));
        redis.expire(kIngresos(uid), p.sesionVerificada());
    }

    /** Cómo entró este ingreso ("codigo", "dispositivo", "directo") o null si no pasó por Usuarios. */
    public String nivel(String uid, Object authTime) {
        return redis.opsForValue().get(kVerificada(uid, authTime));
    }

    /** true si este ingreso ya pasó por Usuarios (con o sin código). */
    public boolean estaVerificada(String uid, Object authTime) {
        return nivel(uid, authTime) != null;
    }

    /** true si el ingreso pasó el segundo paso (código o dispositivo de confianza). */
    public static boolean pasoSegundoPaso(String nivel) {
        return CON_CODIGO.equals(nivel) || DISPOSITIVO.equals(nivel);
    }

    /**
     * Cierra un ingreso en el servidor (botón Salir).
     * Esta parte borra su marca y en esta parte lo anota como cerrado por 30 días:
     * el BFF rechaza cualquier token de ese ingreso, aunque Firebase lo renueve, sea cual sea el rol.
     */
    public void cerrarIngreso(String uid, Object authTime) {
        redis.delete(kVerificada(uid, authTime));
        redis.opsForValue().set(kSalida(uid, authTime), "1", java.time.Duration.ofDays(30));
        redis.opsForSet().remove(kIngresos(uid), String.valueOf(authTime));
    }

    /**
     * Borra las marcas de todos los ingresos de la cuenta, sin anotarlos como cerrados:
     * la persona sigue con su sesión de Firebase, pero tiene que pasar de nuevo por Usuarios
     * (y poner el código si su cuenta lo pide). Se usa cuando cambia el rol (clienta a pastelería).
     */
    public void cerrarMarcasDe(String uid) {
        java.util.Set<String> ingresos = redis.opsForSet().members(kIngresos(uid));
        if (ingresos != null) {
            for (String at : ingresos) redis.delete(kVerificada(uid, at));
        }
        redis.delete(kIngresos(uid));
    }

    /**
     * "Cerrar las otras sesiones": cierra todos los ingresos de la cuenta menos el actual.
     * Cada uno queda igual que con Salir: sin marca y anotado como cerrado (el BFF lo rechaza).
     * Devuelve cuántos ingresos cortó.
     */
    public int cerrarOtrosIngresos(String uid, Object authTimeActual) {
        String actual = String.valueOf(authTimeActual);
        java.util.Set<String> ingresos = redis.opsForSet().members(kIngresos(uid));
        int n = 0;
        if (ingresos == null) return 0;
        for (String at : ingresos) {
            if (at.equals(actual)) continue;
            cerrarIngreso(uid, at);
            n++;
        }
        return n;
    }

    /** Si está bloqueado, corta con un error 429. */
    private void revisarBloqueo(String usuarioId) {
        if (estaBloqueado(usuarioId)) {
            throw new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "El ingreso está bloqueado por unos minutos. Intenta más tarde.");
        }
    }

    /**
    * Hash del código con la clave secreta CODIGO_SECRETO (HMAC-SHA256).
    * Se mezcla con el id de la persona, así el mismo código da hashes distintos para cada uno.
    */
    private String hmac(String usuarioId, String codigo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(p.secreto().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((usuarioId + ":" + codigo).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
