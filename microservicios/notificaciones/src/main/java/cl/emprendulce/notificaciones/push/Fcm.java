package cl.emprendulce.notificaciones.push;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Manda avisos al celular con Firebase Cloud Messaging (API HTTP v1, gratis en el plan Spark).
 * Sin librería de Firebase: firma un JWT con la llave de la cuenta de servicio, lo cambia por un
 * token de acceso de Google (dura 1 hora y se guarda en memoria) y llama a FCM.
 *
 * Modo prueba: si el archivo de la cuenta de servicio no existe, no manda nada y responde PRUEBA.
 * La llave nunca se escribe en los logs ni sale de este servicio.
 */
@Component
public class Fcm {

    private static final Logger log = LoggerFactory.getLogger(Fcm.class);
    static final String ALCANCE = "https://www.googleapis.com/auth/firebase.messaging";

    /** Cómo terminó un envío. TOKEN_INVALIDO: el celular desinstaló la app o el token venció (hay que borrarlo). */
    public enum Resultado { ENVIADO, PRUEBA, TOKEN_INVALIDO, FALLIDO }

    /** Los datos de la cuenta de servicio que se usan (el resto del JSON se ignora). */
    record Cuenta(String proyecto, String correo, PrivateKey llave, String urlToken) {}

    private final RestClient http;
    private final JsonMapper json;
    private final Cuenta cuenta;
    private final Clock reloj;
    private final String urlFcm;
    private String tokenAcceso;
    private Instant venceAcceso = Instant.EPOCH;

    @org.springframework.beans.factory.annotation.Autowired
    public Fcm(RestClient.Builder http, JsonMapper json, @Value("${emprendulce.push.cuenta-servicio}") String archivo) {
        this(http, json, leerCuenta(json, archivo), Clock.systemUTC(), "https://fcm.googleapis.com");
    }

    /** Para las pruebas: reloj y dirección de FCM a mano. */
    Fcm(RestClient.Builder http, JsonMapper json, Cuenta cuenta, Clock reloj, String urlFcm) {
        this.http = http.build();
        this.json = json;
        this.cuenta = cuenta;
        this.reloj = reloj;
        this.urlFcm = urlFcm;
        log.info(cuenta == null ? "Avisos al celular en modo prueba (sin cuenta de servicio)" : "Avisos al celular activos para el proyecto {}", cuenta == null ? "" : cuenta.proyecto());
    }

    /** true si hay cuenta de servicio (modo real). */
    public boolean activo() {
        return cuenta != null;
    }

    /**
     * Manda un aviso a un celular.
     * datos: lo que la app usa al tocar el aviso (por ejemplo enlace = "pedido:ED-20512"). Todo como texto.
     * canal: el canal de Android ("pedidos", "inventario" o "resumen").
     */
    public synchronized Resultado enviar(String token, String titulo, String cuerpo, Map<String, String> datos, String canal) {
        if (cuenta == null) return Resultado.PRUEBA;
        try {
            // 1. El mensaje: notificación visible + datos para la app, con prioridad alta en Android
            Map<String, Object> notificacion = Map.of("title", titulo, "body", cuerpo);
            Map<String, Object> android = Map.of("priority", "high",
                    "notification", Map.of("channel_id", canal, "sound", "default", "icon", "ic_aviso", "color", "#E8708A"));
            Map<String, Object> mensaje = new LinkedHashMap<>();
            mensaje.put("token", token);
            mensaje.put("notification", notificacion);
            mensaje.put("data", datos);
            mensaje.put("android", android);

            // 2. Lo manda con el token de acceso de Google
            http.post().uri(urlFcm + "/v1/projects/" + cuenta.proyecto() + "/messages:send")
                    .header("Authorization", "Bearer " + tokenAcceso())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(json.writeValueAsString(Map.of("message", mensaje)))
                    .retrieve().toBodilessEntity();
            return Resultado.ENVIADO;
        } catch (HttpClientErrorException e) {
            // 3. 404 o UNREGISTERED: el token ya no sirve. 400 con el token mal formado: tampoco.
            String cuerpoError = e.getResponseBodyAsString();
            if (e.getStatusCode().value() == 404 || cuerpoError.contains("UNREGISTERED")
                    || (e.getStatusCode().value() == 400 && cuerpoError.contains("registration token"))) {
                return Resultado.TOKEN_INVALIDO;
            }
            if (e.getStatusCode().value() == 401) venceAcceso = Instant.EPOCH;   // la próxima vez pide un token nuevo
            log.error("FCM respondió {} al mandar un aviso", e.getStatusCode().value());
            return Resultado.FALLIDO;
        } catch (Exception e) {
            log.error("No se pudo mandar un aviso: {}", e.getMessage());
            return Resultado.FALLIDO;
        }
    }

    /** Token de acceso de Google: lo reutiliza hasta 1 minuto antes de que venza. */
    String tokenAcceso() throws Exception {
        Instant ahora = reloj.instant();
        if (tokenAcceso != null && ahora.isBefore(venceAcceso.minusSeconds(60))) return tokenAcceso;
        var form = new LinkedMultiValueMap<String, String>();
        form.add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer");
        form.add("assertion", firmar(ahora));
        String r = http.post().uri(cuenta.urlToken()).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form).retrieve().body(String.class);
        JsonNode n = json.readTree(r);
        tokenAcceso = n.path("access_token").asText();
        venceAcceso = ahora.plusSeconds(n.path("expires_in").asLong(3600));
        return tokenAcceso;
    }

    /** El JWT firmado con RS256 que se cambia por el token de acceso (vale 1 hora). */
    String firmar(Instant ahora) throws Exception {
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String cabecera = b64.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("iss", cuenta.correo());
        datos.put("scope", ALCANCE);
        datos.put("aud", cuenta.urlToken());
        datos.put("iat", ahora.getEpochSecond());
        datos.put("exp", ahora.getEpochSecond() + 3600);
        String cuerpo = b64.encodeToString(json.writeValueAsBytes(datos));
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(cuenta.llave());
        s.update((cabecera + "." + cuerpo).getBytes(StandardCharsets.US_ASCII));
        return cabecera + "." + cuerpo + "." + b64.encodeToString(s.sign());
    }

    /** Lee el JSON de la cuenta de servicio. Si no existe o está dañado, devuelve null (modo prueba). */
    static Cuenta leerCuenta(JsonMapper json, String archivo) {
        try {
            if (archivo == null || archivo.isBlank() || !Files.isRegularFile(Path.of(archivo))) return null;
            Path p = Path.of(archivo);
            JsonNode n = json.readTree(Files.readString(p));
            return new Cuenta(n.path("project_id").asText(), n.path("client_email").asText(),
                    llave(n.path("private_key").asText()), n.path("token_uri").asText("https://oauth2.googleapis.com/token"));
        } catch (Exception e) {
            log.error("La cuenta de servicio de Firebase no se pudo leer: avisos en modo prueba");
            return null;
        }
    }

    /** La llave privada en formato PEM (PKCS#8) a PrivateKey. */
    static PrivateKey llave(String pem) throws Exception {
        String base = pem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").replaceAll("\\s", "");
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base)));
    }
}
