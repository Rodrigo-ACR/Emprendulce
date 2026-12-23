package cl.emprendulce.postulaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cl.emprendulce.postulaciones.comun.Rut;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Recorrido completo de una postulación contra PostgreSQL y Redis de verdad (sin internet: geocodificar=false). */
@SpringBootTest(properties = "emprendulce.geocodificar=false")
@AutoConfigureMockMvc
@ActiveProfiles("prueba")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PostulacionesTest {

    static final String CAMILA = "00000000-0000-0000-0000-000000000003";
    static final String ANDREA = "00000000-0000-0000-0000-000000000004";

    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate db;
    @Autowired cl.emprendulce.postulaciones.comun.Cifrado cifrado;
    @MockitoBean KafkaTemplate<String, String> kafka;

    static String idAndrea, idCamila;

    RequestPostProcessor como(String uid) {
        redis.opsForValue().set("ed:2fa:ok:" + uid + ":100", "codigo");
        dejarPersona(uid);
        return jwt().jwt(j -> j.subject(uid).claim("auth_time", 100));
    }

    // Hace lo que hace Usuarios al iniciar sesión: deja ed:persona:<uid> en Redis (sacado de los datos de prueba)
    void dejarPersona(String uid) {
        db.queryForList("""
                select json_build_object('id', id, 'nombre', nombre, 'correo', correo, 'rol', rol, 'pasteleriaId', pasteleria_id)::text
                from emprendulce.usuarios where firebase_uid = ?""", String.class, uid)
          .forEach(p -> redis.opsForValue().set("ed:persona:" + uid, p));
    }

    /** Postulación de ejemplo con archivos de la carpeta de la persona indicada. */
    static String form(String usuario, String nombre, String rut) {
        String f = "/api/archivos/postulaciones/" + usuario + "/";
        return """
            {"nombrePasteleria":"%s","rut":"%s","telefono":"+56 9 8765 4321","direccion":"Av. Pajaritos 2500",
             "comuna":"Maipú","descripcion":"Queques y <b>alfajores</b> artesanales",
             "fotos":["%s11111111-1111-1111-1111-111111111111.webp","%s22222222-2222-2222-2222-222222222222.webp"],
             "resolucion":"%s33333333-3333-3333-3333-333333333333.pdf","fotoLocal":null}""".formatted(nombre, rut, f, f, f);
    }

    @AfterAll
    static void limpiar(@Autowired JdbcTemplate d, @Autowired cl.emprendulce.postulaciones.comun.Cifrado c) {
        // El RUT va cifrado: se borra por su huella
        String h1 = c.huella("11111111-1"), h2 = c.huella("76543210-3");
        d.update("delete from emprendulce.pastelerias where rut_huella in (?, ?) or rut in ('11111111-1', '76543210-3')", h1, h2);
        d.update("delete from emprendulce.postulaciones where rut_huella in (?, ?) or rut in ('11111111-1', '76543210-3')", h1, h2);
    }

    @Test @Order(1)
    void rutChileno() {
        assertThat(Rut.valido("11.111.111-1")).isTrue();
        assertThat(Rut.valido("76543210-3")).isTrue();
        assertThat(Rut.valido("12345678-9")).isFalse();
        assertThat(Rut.limpiar("7.654.321-k")).isEqualTo("7654321-K");
    }

    @Test @Order(2)
    void reglasAlPostular() throws Exception {
        var andrea = como("fb-andrea-004");
        mvc.perform(post("/postulaciones").contentType(MediaType.APPLICATION_JSON).content(form(ANDREA, "Dulzura Andina", "11111111-1")))
           .andExpect(status().isUnauthorized());
        // RUT con dígito malo, RUT de una pastelería que ya existe, archivo de otra persona y pastelería postulando
        mvc.perform(post("/postulaciones").with(andrea).contentType(MediaType.APPLICATION_JSON).content(form(ANDREA, "Dulzura Andina", "11111111-2")))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(startsWith("El RUT no es válido")));
        mvc.perform(post("/postulaciones").with(andrea).contentType(MediaType.APPLICATION_JSON).content(form(ANDREA, "Dulzura Andina", "12345678-5")))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje").value("Ese RUT ya tiene una pastelería en Emprendulce."));
        mvc.perform(post("/postulaciones").with(andrea).contentType(MediaType.APPLICATION_JSON).content(form(CAMILA, "Dulzura Andina", "11111111-1")))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(startsWith("Uno de los archivos no corresponde")));
        mvc.perform(post("/postulaciones").with(como("fb-rosa-002")).contentType(MediaType.APPLICATION_JSON).content(form("00000000-0000-0000-0000-000000000002", "Otra", "11111111-1")))
           .andExpect(status().isForbidden());
        mvc.perform(post("/postulaciones").with(andrea).contentType(MediaType.APPLICATION_JSON)
                .content(form(ANDREA, "Dulzura Andina", "11111111-1").replace("+56 9 8765 4321", "123")))
           .andExpect(status().isBadRequest());
    }

    @Test @Order(3)
    void postularYVerLaMia() throws Exception {
        var andrea = como("fb-andrea-004");
        mvc.perform(post("/postulaciones").with(andrea).contentType(MediaType.APPLICATION_JSON).content(form(ANDREA, "Dulzura Andina", "11.111.111-1")))
           .andExpect(status().isCreated()).andExpect(jsonPath("$.numero").value(matchesPattern("P-\\d{5}")));
        verify(kafka).send(eq("postulaciones.eventos"), contains("P-"), contains("POSTULACION_RECIBIDA"));
        // Una sola abierta a la vez
        mvc.perform(post("/postulaciones").with(andrea).contentType(MediaType.APPLICATION_JSON).content(form(ANDREA, "Dulzura Andina 2", "11111111-1")))
           .andExpect(status().isConflict());
        mvc.perform(get("/postulaciones/mia").with(andrea))
           .andExpect(jsonPath("$.estado").value("recibida")).andExpect(jsonPath("$.nombre_pasteleria").value("Dulzura Andina"));
        // Quedó guardada limpia: RUT con formato, teléfono +56 y la descripción sin HTML
        var f = db.queryForMap("select rut, rut_huella, telefono, descripcion, jsonb_array_length(fotos) n from emprendulce.postulaciones where usuario_id = ?::uuid and estado = 'recibida'", ANDREA);
        // En la base van cifrados (con huella); descifrados son los que escribió
        assertThat((String) f.get("rut")).startsWith("v1:");
        assertThat((String) f.get("telefono")).startsWith("v1:");
        assertThat(f.get("rut_huella")).isEqualTo(cifrado.huella("11111111-1"));
        assertThat(cifrado.descifrar((String) f.get("rut"))).isEqualTo("11111111-1");
        assertThat(cifrado.descifrar((String) f.get("telefono"))).isEqualTo("+56987654321");
        assertThat(f.get("descripcion")).isEqualTo("Queques y alfajores artesanales");
        assertThat(f.get("n")).isEqualTo(2);
    }

    @Test @Order(4)
    void soloElAdminRevisa() throws Exception {
        mvc.perform(get("/postulaciones/admin").with(como("fb-camila-003"))).andExpect(status().isForbidden());
        var r = mvc.perform(get("/postulaciones/admin").with(como("fb-admin-001")))
                   .andExpect(status().isOk()).andExpect(jsonPath("$.pendientes").value(greaterThanOrEqualTo(1)))
                   .andExpect(jsonPath("$.postulaciones[0].correo").isString())
                   .andExpect(jsonPath("$.postulaciones[?(@.nombre_pasteleria == 'Dulzura Andina')].fotos[0]").value(hasItem(endsWith(".webp"))))
                   .andReturn();
        java.util.List<String> ids = JsonPath.read(r.getResponse().getContentAsString(), "$.postulaciones[?(@.nombre_pasteleria == 'Dulzura Andina')].id");
        idAndrea = ids.get(0);
    }

    @Test @Order(5)
    void aprobarCreaLaPasteleria() throws Exception {
        var admin = como("fb-admin-001");
        mvc.perform(patch("/postulaciones/admin/" + idAndrea).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":false,\"motivo\":\"no\"}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(startsWith("Escribe el motivo")));
        mvc.perform(patch("/postulaciones/admin/" + idAndrea).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"aprobar\":true,\"producto\":\"queque de naranja\"}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("aprobada"))
           .andExpect(jsonPath("$.datos.slug").value("dulzura-andina")).andExpect(jsonPath("$.datos.ubicacion").value("comuna"));
        verify(kafka).send(eq("postulaciones.eventos"), contains("P-"), contains("POSTULACION_APROBADA"));
        // El correo va como texto en el evento (en la base es citext y no debe salir como objeto)
        verify(kafka).send(eq("postulaciones.eventos"), contains("P-"), contains("\"correo\":\"andrea@gmail.com\""));
        // El evento lleva a quién aprobar y su pastelería: con eso Usuarios cambia el rol (Postulaciones ya no toca esa tabla)
        verify(kafka).send(eq("postulaciones.eventos"), contains("P-"), contains("\"usuarioId\":\"" + ANDREA + "\""));
        verify(kafka).send(eq("postulaciones.eventos"), contains("P-"), contains("\"pasteleriaId\":\""));
        // Postulaciones no cambió el rol directo en la tabla de usuarios
        assertThat(db.queryForObject("select rol::text from emprendulce.usuarios where id = ?::uuid", String.class, ANDREA)).isEqualTo("cliente");
        // Su pastelería quedó en Maipú
        var pa = db.queryForMap("select nombre, comuna, round(ST_Y(ubicacion::geometry)::numeric, 2) lat, historia from emprendulce.pastelerias where slug = 'dulzura-andina'");
        assertThat(pa.get("comuna")).isEqualTo("Maipú");
        assertThat(pa.get("lat").toString()).isEqualTo("-33.51");
        assertThat(pa.get("historia")).isEqualTo("Queques y alfajores artesanales");
        mvc.perform(get("/postulaciones/mia").with(como("fb-andrea-004")))
           .andExpect(jsonPath("$.estado").value("aprobada")).andExpect(jsonPath("$.slug").value("dulzura-andina"));
        // No se puede decidir dos veces
        mvc.perform(patch("/postulaciones/admin/" + idAndrea).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":true}"))
           .andExpect(status().isConflict());
    }

    @Test @Order(6)
    void rechazarYVolverAPostular() throws Exception {
        var camila = como("fb-camila-003");
        var admin = como("fb-admin-001");
        var r = mvc.perform(post("/postulaciones").with(camila).contentType(MediaType.APPLICATION_JSON).content(form(CAMILA, "Pastelería Dulzura Andina", "76543210-3")))
                   .andExpect(status().isCreated()).andReturn();
        idCamila = db.queryForObject("select id::text from emprendulce.postulaciones where usuario_id = ?::uuid and estado = 'recibida'", String.class, CAMILA);
        mvc.perform(patch("/postulaciones/admin/" + idCamila).with(admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"aprobar\":false,\"motivo\":\"Falta la resolución sanitaria vigente del local.\"}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("rechazada"));
        verify(kafka).send(eq("postulaciones.eventos"), contains("P-"), contains("POSTULACION_RECHAZADA"));
        mvc.perform(get("/postulaciones/mia").with(camila))
           .andExpect(jsonPath("$.estado").value("rechazada")).andExpect(jsonPath("$.motivo_rechazo").value("Falta la resolución sanitaria vigente del local."));
        // Puede volver a postular; y si la aprueban, el nombre repetido recibe otra dirección corta
        mvc.perform(post("/postulaciones").with(camila).contentType(MediaType.APPLICATION_JSON).content(form(CAMILA, "Pastelería Dulzura Andina", "76543210-3")))
           .andExpect(status().isCreated());
        String nueva = db.queryForObject("select id::text from emprendulce.postulaciones where usuario_id = ?::uuid and estado = 'recibida'", String.class, CAMILA);
        mvc.perform(patch("/postulaciones/admin/" + nueva).with(admin).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":true}"))
           .andExpect(jsonPath("$.datos.slug").value("dulzura-andina-2"));
        mvc.perform(get("/postulaciones/admin?revisadas=true").with(admin)).andExpect(jsonPath("$.postulaciones", hasSize(greaterThanOrEqualTo(3))));
    }
}
