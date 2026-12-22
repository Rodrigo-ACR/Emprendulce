package cl.emprendulce.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Prueba el flujo completo contra PostgreSQL y Redis de verdad.
 * Kafka se reemplaza por un doble para leer el código que se habría mandado por correo.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prueba")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FlujoDosPasosTest {

    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate db;
    @MockitoBean KafkaTemplate<String, String> kafka;

    static String cookieDispositivo;
    static String codigo;

    /** Token como los de Firebase: sub = uid, auth_time = momento del ingreso. */
    static RequestPostProcessor token(String uid, long authTime, String correo) {
        return jwt().jwt(j -> j.subject(uid).claim("auth_time", authTime).claim("email", correo).claim("email_verified", true));
    }
    /** Token de una cuenta recién creada que todavía no abre el enlace de su correo. */
    static RequestPostProcessor tokenSinVerificar(String uid, String correo) {
        return jwt().jwt(j -> j.subject(uid).claim("auth_time", 1).claim("email", correo).claim("email_verified", false));
    }
    static final RequestPostProcessor ROSA = token("fb-rosa-002", 1000, "rosa@donarosa.cl");

    @BeforeAll
    static void limpiar(@Autowired StringRedisTemplate r, @Autowired JdbcTemplate d) {
        r.getConnectionFactory().getConnection().serverCommands().flushDb();
        d.update("delete from emprendulce.sesiones_dispositivo");
        d.update("delete from emprendulce.usuarios where firebase_uid like 'fb-prueba-%'");
    }

    String ultimoCodigo() {
        ArgumentCaptor<String> msg = ArgumentCaptor.forClass(String.class);
        verify(kafka, atLeastOnce()).send(eq("seguridad.eventos"), anyString(), msg.capture());
        String m = msg.getAllValues().stream().filter(x -> x.contains("CODIGO_SOLICITADO")).reduce((a, b) -> b).orElseThrow();
        codigo = m.replaceAll(".*\"codigo\":\"(\\d{6})\".*", "$1");
        return codigo;
    }

    @Test @Order(1)
    void sinTokenNoEntra() throws Exception {
        mvc.perform(get("/usuarios/yo")).andExpect(status().isUnauthorized());
    }

    @Test @Order(2)
    void pasteleriaPideCodigo() throws Exception {
        mvc.perform(get("/usuarios/yo").with(ROSA))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.rol").value("pasteleria"))
           .andExpect(jsonPath("$.verificado").value(false));
        mvc.perform(post("/usuarios/sesion").with(ROSA))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.pideCodigo").value(true))
           .andExpect(jsonPath("$.correoOculto").value("ro****@donarosa.cl"));
        ultimoCodigo();
        assertThat(codigo).matches("\\d{6}");
        // En Redis no queda el código, solo su hash
        assertThat(redis.opsForHash().entries("ed:2fa:codigo:00000000-0000-0000-0000-000000000002").toString())
            .doesNotContain(codigo);
    }

    @Test @Order(3)
    void sinVerificarNoPasaALoProtegido() throws Exception {
        mvc.perform(patch("/usuarios/yo/dos-pasos").with(ROSA).contentType(MediaType.APPLICATION_JSON).content("{\"activa\":true}"))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.mensaje").value("Falta la verificación en dos pasos."));
    }

    @Test @Order(4)
    void reenviarAntesDe30SegundosNoSePuede() throws Exception {
        mvc.perform(post("/usuarios/dos-pasos/reenviar").with(ROSA)).andExpect(status().isTooManyRequests());
    }

    @Test @Order(5)
    void codigoMaloDescuentaIntentos() throws Exception {
        String malo = codigo.equals("000000") ? "111111" : "000000";
        mvc.perform(post("/usuarios/dos-pasos/verificar").with(ROSA).contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"" + malo + "\"}"))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.mensaje").value("Código incorrecto. Te quedan 4 intentos."));
        mvc.perform(post("/usuarios/dos-pasos/verificar").with(ROSA).contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"12ab\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("El código son 6 números"));
    }

    @Test @Order(6)
    void codigoBuenoEntraYConfiaEnElDispositivo() throws Exception {
        var r = mvc.perform(post("/usuarios/dos-pasos/verificar").with(ROSA).header("User-Agent", "Mozilla/5.0 (Windows NT 10.0) Chrome/140")
                .contentType(MediaType.APPLICATION_JSON).content("{\"codigo\":\"" + codigo + "\",\"confiarDispositivo\":true}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.usuario.verificado").value(true))
           .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.containsString("HttpOnly")))
           .andReturn();
        cookieDispositivo = r.getResponse().getCookie("ed_disp").getValue();
        assertThat(db.queryForObject("select dispositivo from emprendulce.sesiones_dispositivo", String.class)).isEqualTo("Chrome en Windows");
        // Un solo uso: el mismo código ya no sirve
        mvc.perform(post("/usuarios/dos-pasos/verificar").with(ROSA).contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"123456\"}"))
           .andExpect(status().isGone());
        mvc.perform(get("/usuarios/yo").with(ROSA)).andExpect(jsonPath("$.verificado").value(true));
    }

    @Test @Order(7)
    void pasteleriaNoPuedeApagarLosDosPasos() throws Exception {
        mvc.perform(patch("/usuarios/yo/dos-pasos").with(ROSA).contentType(MediaType.APPLICATION_JSON).content("{\"activa\":false}"))
           .andExpect(status().isForbidden());
    }

    @Test @Order(8)
    void dispositivoDeConfianzaNoPideCodigo() throws Exception {
        var nuevoIngreso = token("fb-rosa-002", 2000, "rosa@donarosa.cl");
        mvc.perform(post("/usuarios/sesion").with(nuevoIngreso).cookie(new Cookie("ed_disp", cookieDispositivo)))
           .andExpect(jsonPath("$.pideCodigo").value(false))
           .andExpect(jsonPath("$.usuario.verificado").value(true));
        // Con una cookie inventada, sí lo pide
        var otroIngreso = token("fb-rosa-002", 3000, "rosa@donarosa.cl");
        redis.delete("ed:2fa:reenvio:00000000-0000-0000-0000-000000000002");
        mvc.perform(post("/usuarios/sesion").with(otroIngreso).cookie(new Cookie("ed_disp", "inventada")))
           .andExpect(jsonPath("$.pideCodigo").value(true));
        ultimoCodigo();
    }

    @Test @Order(9)
    void cincoErroresBloquean() throws Exception {
        var ingreso = token("fb-rosa-002", 3000, "rosa@donarosa.cl");
        String malo = codigo.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 4; i++) {
            mvc.perform(post("/usuarios/dos-pasos/verificar").with(ingreso).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"codigo\":\"" + malo + "\"}")).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/usuarios/dos-pasos/verificar").with(ingreso).contentType(MediaType.APPLICATION_JSON)
                .content("{\"codigo\":\"" + malo + "\"}"))
           .andExpect(status().isTooManyRequests())
           .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.startsWith("Bloqueamos el ingreso")));
        // Bloqueado: ni el código correcto sirve
        mvc.perform(post("/usuarios/sesion").with(ingreso)).andExpect(status().isTooManyRequests());
    }

    @Test @Order(10)
    void clientaSinDosPasosEntraDirecto() throws Exception {
        mvc.perform(post("/usuarios/sesion").with(token("fb-andrea-004", 1, "andrea@gmail.com")))
           .andExpect(jsonPath("$.pideCodigo").value(false))
           .andExpect(jsonPath("$.usuario.rol").value("cliente"));
    }

    @Test @Order(11)
    void registro() throws Exception {
        // Sin confirmar el correo no se puede crear el perfil (hallazgo 3 de la auditoría)
        mvc.perform(post("/usuarios/registro").with(tokenSinVerificar("fb-prueba-009", "ajeno@gmail.com")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Alguien\"}"))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.mensaje").value("Primero confirma tu correo con el enlace que te mandamos."));
        var nueva = token("fb-prueba-001", 1, "nueva@gmail.com");
        mvc.perform(post("/usuarios/registro").with(nueva).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"<script>alert(1)</script>\"}"))
           .andExpect(status().isBadRequest());
        mvc.perform(post("/usuarios/registro").with(nueva).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Javiera Rojas\",\"telefono\":\"+56944444444\",\"aceptaOfertas\":true}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.rol").value("cliente"));
        mvc.perform(post("/usuarios/registro").with(nueva).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Javiera\"}"))
           .andExpect(status().isConflict());
        // Mismo correo con otra cuenta de Firebase
        mvc.perform(post("/usuarios/registro").with(token("fb-prueba-002", 1, "NUEVA@gmail.com")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"nombre\":\"Otra\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.mensaje").value("Ese correo ya tiene una cuenta."));
    }

    @Test @Order(12)
    void salirInvalidaElIngresoEnElServidor() throws Exception {
        // El ingreso 1000 de Rosa ya pasó los dos pasos (prueba 6)
        mvc.perform(get("/usuarios/yo").with(ROSA)).andExpect(jsonPath("$.verificado").value(true));
        mvc.perform(post("/usuarios/salir").with(ROSA)).andExpect(status().isNoContent());
        // El mismo token ya no sirve para nada protegido
        mvc.perform(get("/usuarios/yo").with(ROSA)).andExpect(jsonPath("$.verificado").value(false));
        mvc.perform(patch("/usuarios/yo/dos-pasos").with(ROSA).contentType(MediaType.APPLICATION_JSON).content("{\"activa\":true}"))
           .andExpect(status().isUnauthorized());
        assertThat(redis.hasKey("ed:2fa:ok:fb-rosa-002:1000")).isFalse();
    }

    @Autowired cl.emprendulce.usuarios.servicio.CodigoDosPasos codigos;

    @Test @Order(13)
    void intentosSimultaneosNoPasanDeCinco() throws Exception {
        // 30 códigos malos al mismo tiempo: solo 5 alcanzan a compararse, el resto choca con el bloqueo
        String id = "00000000-0000-0000-0000-0000000000aa";
        redis.delete("ed:2fa:reenvio:" + id);
        redis.delete("ed:2fa:envios:" + id);
        String bueno = codigos.generar(id);
        String malo = bueno.equals("000000") ? "111111" : "000000";
        var incorrectos = new java.util.concurrent.atomic.AtomicInteger();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(15);
        var tareas = new java.util.ArrayList<java.util.concurrent.Callable<Void>>();
        for (int i = 0; i < 30; i++) {
            tareas.add(() -> {
                try { codigos.verificar(id, malo); }
                catch (cl.emprendulce.usuarios.servicio.ErrorNegocio e) {
                    if (e.getMessage().startsWith("Código incorrecto")) incorrectos.incrementAndGet();
                }
                return null;
            });
        }
        pool.invokeAll(tareas);
        pool.shutdown();
        // 4 respuestas "incorrecto" y el quinto bloquea: nunca más de 5 comparaciones
        assertThat(incorrectos.get()).isEqualTo(4);
        assertThat(codigos.estaBloqueado(id)).isTrue();
        assertThat(redis.hasKey("ed:2fa:codigo:" + id)).isFalse();
    }

    @Test @Order(14)
    void cerrarLasOtrasCortaLosIngresosAbiertos() throws Exception {
        // Andrea entra desde dos lados (auth_time 10 y 11)
        var celular = token("fb-andrea-004", 10, "andrea@gmail.com");
        var pc = token("fb-andrea-004", 11, "andrea@gmail.com");
        mvc.perform(post("/usuarios/sesion").with(celular)).andExpect(jsonPath("$.pideCodigo").value(false));
        mvc.perform(post("/usuarios/sesion").with(pc)).andExpect(jsonPath("$.pideCodigo").value(false));
        // Desde el PC aprieta "Cerrar las otras"
        mvc.perform(post("/usuarios/yo/cerrar-sesiones").with(pc))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.cerradas").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)));
        // El celular queda fuera (y anotado como cerrado para el BFF); el PC sigue dentro
        assertThat(redis.hasKey("ed:2fa:ok:fb-andrea-004:10")).isFalse();
        assertThat(redis.hasKey("ed:salida:fb-andrea-004:10")).isTrue();
        mvc.perform(get("/usuarios/yo").with(celular)).andExpect(jsonPath("$.verificado").value(false));
        mvc.perform(get("/usuarios/yo").with(pc)).andExpect(jsonPath("$.verificado").value(true));
    }

    @Test @Order(15)
    void marcaDeClientaNoSirveParaPasteleria() throws Exception {
        // Simula a Rosa con una marca "directo" de cuando era clienta (antes de aprobar su postulación)
        redis.delete("ed:2fa:bloqueo:00000000-0000-0000-0000-000000000002");
        redis.delete("ed:2fa:reenvio:00000000-0000-0000-0000-000000000002");
        redis.delete("ed:2fa:envios:00000000-0000-0000-0000-000000000002");
        redis.opsForValue().set("ed:2fa:ok:fb-rosa-002:7000", "directo");
        var ingreso = token("fb-rosa-002", 7000, "rosa@donarosa.cl");
        mvc.perform(get("/usuarios/yo").with(ingreso)).andExpect(jsonPath("$.verificado").value(false));
        mvc.perform(patch("/usuarios/yo/dos-pasos").with(ingreso).contentType(MediaType.APPLICATION_JSON).content("{\"activa\":true}"))
           .andExpect(status().isUnauthorized());
        // Al iniciar sesión le pide el código, aunque tenga esa marca
        mvc.perform(post("/usuarios/sesion").with(ingreso)).andExpect(jsonPath("$.pideCodigo").value(true));
    }

    @Autowired cl.emprendulce.usuarios.eventos.ConsumidorPostulaciones consumidor;

    @Test @Order(16)
    void personaQuedaEnRedisAlIniciarSesion() throws Exception {
        // Andrea (clienta, sin dos pasos) inicia sesión: sus datos quedan en Redis para los demás servicios
        mvc.perform(post("/usuarios/sesion").with(token("fb-andrea-004", 20, "andrea@gmail.com"))).andExpect(jsonPath("$.pideCodigo").value(false));
        String persona = redis.opsForValue().get("ed:persona:fb-andrea-004");
        assertThat(persona).contains("\"rol\":\"cliente\"").contains("\"pasteleriaId\":null").doesNotContain("telefono");
    }

    @Test @Order(17)
    void aprobarPostulacionLaVuelvePasteleria() throws Exception {
        // Andrea es clienta con una sesión abierta (marca "directo")
        mvc.perform(post("/usuarios/sesion").with(token("fb-andrea-004", 30, "andrea@gmail.com"))).andExpect(jsonPath("$.pideCodigo").value(false));
        assertThat(redis.hasKey("ed:2fa:ok:fb-andrea-004:30")).isTrue();
        String andrea = db.queryForObject("select id::text from emprendulce.usuarios where firebase_uid = 'fb-andrea-004'", String.class);
        // Llega el evento de Postulaciones
        consumidor.procesar("{\"tipo\":\"POSTULACION_APROBADA\",\"postulacion\":\"PO-1\",\"usuarioId\":\"" + andrea
                + "\",\"pasteleriaId\":\"00000000-0000-0000-0000-0000000000e9\"}");
        // Ahora es pastelería, con su pastelería, dos pasos activos (trigger) y sin la sesión de clienta
        var u = db.queryForMap("select rol::text rol, pasteleria_id::text pa, dos_pasos_activa from emprendulce.usuarios where id = ?::uuid", andrea);
        assertThat(u.get("rol")).isEqualTo("pasteleria");
        assertThat(u.get("pa")).isEqualTo("00000000-0000-0000-0000-0000000000e9");
        assertThat(u.get("dos_pasos_activa")).isEqualTo(true);
        assertThat(redis.hasKey("ed:2fa:ok:fb-andrea-004:30")).isFalse();
        assertThat(redis.opsForValue().get("ed:persona:fb-andrea-004")).contains("\"rol\":\"pasteleria\"");
        // Si vuelve a entrar, ahora le pide el código
        mvc.perform(post("/usuarios/sesion").with(token("fb-andrea-004", 31, "andrea@gmail.com"))).andExpect(jsonPath("$.pideCodigo").value(true));
        // Lo deja como estaba para las demás pruebas
        db.update("update emprendulce.usuarios set rol = 'cliente', dos_pasos_activa = false, pasteleria_id = null where id = ?::uuid", andrea);
    }

    @AfterAll
    static void borrar(@Autowired JdbcTemplate d, @Autowired StringRedisTemplate r) {
        d.update("delete from emprendulce.sesiones_dispositivo");
        d.update("delete from emprendulce.usuarios where firebase_uid like 'fb-prueba-%'");
        r.getConnectionFactory().getConnection().serverCommands().flushDb();
    }
}
