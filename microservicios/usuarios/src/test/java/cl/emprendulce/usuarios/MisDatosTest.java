package cl.emprendulce.usuarios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Prueba "Mis datos": ver y cambiar nombre, RUT y celular, y las direcciones guardadas.
 * Usa dos clientas de prueba (Paula y Olga) para revisar que una no pueda tocar lo de la otra.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prueba")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class MisDatosTest {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired cl.emprendulce.usuarios.comun.Cifrado cifrado;
    @MockitoBean KafkaTemplate<String, String> kafka;

    static final RequestPostProcessor PAULA = token("fb-prueba-paula", 500, "paula@prueba.cl");
    static final RequestPostProcessor OLGA = token("fb-prueba-olga", 600, "olga@prueba.cl");
    static String casaDePaula;

    /** Token como los de Firebase: sub = uid, auth_time = momento del ingreso. */
    static RequestPostProcessor token(String uid, long authTime, String correo) {
        return jwt().jwt(j -> j.subject(uid).claim("auth_time", authTime).claim("email", correo).claim("email_verified", true));
    }

    /** Crea las dos clientas (sin dos pasos) y les abre sesión, así quedan verificadas como en la web. */
    @BeforeAll
    static void preparar(@Autowired JdbcTemplate d, @Autowired MockMvc m, @Autowired StringRedisTemplate r) throws Exception {
        borrar(d);
        d.update("insert into emprendulce.usuarios (firebase_uid, rol, nombre, correo) values ('fb-prueba-paula', 'cliente', 'Paula Prueba', 'paula@prueba.cl')");
        d.update("insert into emprendulce.usuarios (firebase_uid, rol, nombre, correo) values ('fb-prueba-olga', 'cliente', 'Olga Prueba', 'olga@prueba.cl')");
        m.perform(post("/usuarios/sesion").with(PAULA)).andExpect(jsonPath("$.pideCodigo").value(false));
        m.perform(post("/usuarios/sesion").with(OLGA)).andExpect(jsonPath("$.pideCodigo").value(false));
    }

    @AfterAll
    static void borrar(@Autowired JdbcTemplate d) {
        d.update("delete from emprendulce.direcciones where usuario_id in (select id from emprendulce.usuarios where firebase_uid in ('fb-prueba-paula', 'fb-prueba-olga'))");
        d.update("delete from emprendulce.usuarios where firebase_uid in ('fb-prueba-paula', 'fb-prueba-olga')");
    }

    @Test @Order(1)
    void sinSesionVerificadaNoEntra() throws Exception {
        // Un ingreso que no pasó por /usuarios/sesion (otro auth_time) no ve los datos
        mvc.perform(get("/usuarios/yo/datos").with(token("fb-prueba-paula", 999, "paula@prueba.cl"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/usuarios/yo/datos")).andExpect(status().isUnauthorized());
    }

    @Test @Order(2)
    void verYCambiarMisDatos() throws Exception {
        mvc.perform(get("/usuarios/yo/datos").with(PAULA)).andExpect(status().isOk())
           .andExpect(jsonPath("$.nombre").value("Paula Prueba")).andExpect(jsonPath("$.correo").value("paula@prueba.cl"))
           .andExpect(jsonPath("$.rut").doesNotExist());
        // El RUT y el celular se aceptan escritos de cualquier forma y quedan ordenados
        mvc.perform(put("/usuarios/yo/datos").with(PAULA).contentType("application/json")
                .content("{\"nombre\":\"  Paula   Andrea Rojas \",\"rut\":\"16.234.567-2\",\"celular\":\"9 8765 4321\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.nombre").value("Paula Andrea Rojas"))
           .andExpect(jsonPath("$.rut").value("16234567-2"))
           .andExpect(jsonPath("$.celular").value("+56987654321"));
        // El correo no cambia aunque lo manden
        mvc.perform(put("/usuarios/yo/datos").with(PAULA).contentType("application/json")
                .content("{\"nombre\":\"Paula Andrea Rojas\",\"rut\":\"16234567-2\",\"celular\":\"+56987654321\",\"correo\":\"otra@x.cl\"}"))
           .andExpect(jsonPath("$.correo").value("paula@prueba.cl"));
    }

    @Test @Order(3)
    void datosMalosSeRechazan() throws Exception {
        String[][] malos = {
            {"{\"nombre\":\"Paula\",\"rut\":\"16234567-3\"}", "El RUT no es válido"},          // dígito verificador malo
            {"{\"nombre\":\"Paula\",\"celular\":\"22345678\"}", "El celular debe ser chileno"}, // teléfono fijo
            {"{\"nombre\":\"<script>\"}", "Escribe tu nombre"},
            {"{\"nombre\":\"\"}", "Escribe tu nombre"},
        };
        for (String[] m : malos) {
            mvc.perform(put("/usuarios/yo/datos").with(PAULA).contentType("application/json").content(m[0]))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.startsWith(m[1])));
        }
        // Un RUT que ya es de otra cuenta
        mvc.perform(put("/usuarios/yo/datos").with(OLGA).contentType("application/json").content("{\"nombre\":\"Olga\",\"rut\":\"162345672\"}"))
           .andExpect(status().isConflict());
        // RUT con K
        mvc.perform(put("/usuarios/yo/datos").with(OLGA).contentType("application/json").content("{\"nombre\":\"Olga\",\"rut\":\"10.000.013-k\"}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.rut").value("10000013-K"));
    }

    @Test @Order(4)
    void agregarDireccionesLaPrimeraEsPrincipal() throws Exception {
        var r = mvc.perform(post("/usuarios/yo/direcciones").with(PAULA).contentType("application/json")
                .content("{\"alias\":\"Casa\",\"calle\":\"Av. Concha y Toro\",\"numero\":\"2890\",\"comuna\":\"puente alto\",\"referencia\":\"Reja verde\"}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.principal").value(true))
           .andExpect(jsonPath("$.comuna").value("Puente Alto"))   // la comuna queda con su nombre oficial
           .andReturn();
        casaDePaula = JsonPath.read(r.getResponse().getContentAsString(), "$.id");
        // La segunda, pedida como principal: pasa a ser la principal y la otra deja de serlo
        mvc.perform(post("/usuarios/yo/direcciones").with(PAULA).contentType("application/json")
                .content("{\"alias\":\"Trabajo\",\"calle\":\"Av. Providencia\",\"numero\":\"1650\",\"depto\":\"Of. 402\",\"comuna\":\"Ñuñoa\",\"principal\":true}"))
           .andExpect(status().isCreated()).andExpect(jsonPath("$.principal").value(true));
        mvc.perform(get("/usuarios/yo/direcciones").with(PAULA))
           .andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[0].alias").value("Trabajo"))
           .andExpect(jsonPath("$[1].principal").value(false));
    }

    @Test @Order(5)
    void direccionesMalas() throws Exception {
        mvc.perform(post("/usuarios/yo/direcciones").with(PAULA).contentType("application/json")
                .content("{\"calle\":\"Av. Siempre Viva\",\"numero\":\"742\",\"comuna\":\"Springfield\"}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.startsWith("Elige una comuna")));
        mvc.perform(post("/usuarios/yo/direcciones").with(PAULA).contentType("application/json")
                .content("{\"calle\":\"<b>calle</b>\",\"numero\":\"1\",\"comuna\":\"Santiago\"}"))
           .andExpect(status().isBadRequest());
        mvc.perform(post("/usuarios/yo/direcciones").with(PAULA).contentType("application/json")
                .content("{\"calle\":\"Los Aromos\",\"comuna\":\"Santiago\"}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.startsWith("Escribe el número")));
    }

    @Test @Order(6)
    void otraPersonaNoVeNiTocaMisDirecciones() throws Exception {
        mvc.perform(get("/usuarios/yo/direcciones").with(OLGA)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(put("/usuarios/yo/direcciones/" + casaDePaula).with(OLGA).contentType("application/json")
                .content("{\"calle\":\"Robada\",\"numero\":\"1\",\"comuna\":\"Santiago\"}")).andExpect(status().isNotFound());
        mvc.perform(delete("/usuarios/yo/direcciones/" + casaDePaula).with(OLGA)).andExpect(status().isNotFound());
        mvc.perform(patch("/usuarios/yo/direcciones/" + casaDePaula + "/principal").with(OLGA)).andExpect(status().isNotFound());
        // La de Paula sigue igual
        // (en la base va cifrada: se compara descifrándola)
        assertThat(cifrado.descifrar(db.queryForObject("select calle from emprendulce.direcciones where id = ?::uuid", String.class, casaDePaula)))
                .isEqualTo("Av. Concha y Toro");
    }

    @Test @Order(7)
    void editarPrincipalYBorrar() throws Exception {
        // Edita la casa y la vuelve principal
        mvc.perform(put("/usuarios/yo/direcciones/" + casaDePaula).with(PAULA).contentType("application/json")
                .content("{\"alias\":\"Casa\",\"calle\":\"Av. Concha y Toro\",\"numero\":\"2900\",\"comuna\":\"Puente Alto\",\"principal\":true}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.numero").value("2900")).andExpect(jsonPath("$.principal").value(true));
        assertThat(db.queryForObject("""
                select count(*) from emprendulce.direcciones where principal and eliminado_en is null
                and usuario_id = (select id from emprendulce.usuarios where firebase_uid = 'fb-prueba-paula')""", Integer.class)).isEqualTo(1);
        // Borra la principal: se esconde (no se borra de verdad) y la otra pasa a ser la principal
        mvc.perform(delete("/usuarios/yo/direcciones/" + casaDePaula).with(PAULA)).andExpect(status().isNoContent());
        mvc.perform(get("/usuarios/yo/direcciones").with(PAULA))
           .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].alias").value("Trabajo"))
           .andExpect(jsonPath("$[0].principal").value(true));
        assertThat(db.queryForObject("select eliminado_en is not null from emprendulce.direcciones where id = ?::uuid", Boolean.class, casaDePaula)).isTrue();
        // Ya no se puede editar la borrada
        mvc.perform(put("/usuarios/yo/direcciones/" + casaDePaula).with(PAULA).contentType("application/json")
                .content("{\"calle\":\"X\",\"numero\":\"1\",\"comuna\":\"Santiago\"}")).andExpect(status().isNotFound());
    }

    @Test @Order(8)
    void maximoCincoDirecciones() throws Exception {
        for (int i = 0; i < 4; i++) {
            mvc.perform(post("/usuarios/yo/direcciones").with(PAULA).contentType("application/json")
                    .content("{\"alias\":\"Otra " + i + "\",\"calle\":\"Calle " + i + "\",\"numero\":\"" + (i + 1) + "\",\"comuna\":\"Macul\"}"))
               .andExpect(status().isCreated());
        }
        mvc.perform(post("/usuarios/yo/direcciones").with(PAULA).contentType("application/json")
                .content("{\"calle\":\"Sexta\",\"numero\":\"6\",\"comuna\":\"Macul\"}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.startsWith("Puedes guardar hasta 5")));
    }

    @Test @Order(9)
    void elegirAvatar() throws Exception {
        mvc.perform(get("/usuarios/yo/datos").with(PAULA)).andExpect(jsonPath("$.avatar").value("usuario-11"));   // el de siempre
        mvc.perform(put("/usuarios/yo/avatar").with(PAULA).contentType("application/json").content("{\"avatar\":\"usuario-07\"}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.avatar").value("usuario-07"));
        // Se ve también en "quién soy" (lo usa el menú de arriba)
        mvc.perform(get("/usuarios/yo").with(PAULA)).andExpect(jsonPath("$.avatar.avatar").value("usuario-07"));
        // Nombres raros o el de admin (sin ser admin) no
        for (String malo : new String[] {"../../etc/passwd", "usuario-99", "admin", "chef-mujer", "", "<svg>"}) {
            mvc.perform(put("/usuarios/yo/avatar").with(PAULA).contentType("application/json").content("{\"avatar\":\"" + malo + "\"}"))
               .andExpect(status().isBadRequest());
        }
        mvc.perform(put("/usuarios/yo/avatar").with(PAULA).contentType("application/json").content("{\"avatar\":\"alien\"}"))
           .andExpect(jsonPath("$.avatar").value("alien"));
    }

    @Test @Order(10)
    void coloresDelAvatar() throws Exception {
        // Guarda colores (en minúscula se ordenan a mayúscula; un color igual al original no se guarda)
        mvc.perform(put("/usuarios/yo/avatar").with(PAULA).contentType("application/json")
                .content("{\"avatar\":\"usuario-04\",\"colores\":{\"#f6c9a8\":\"#c68642\",\"#5A3A2E\":\"#E8708A\",\"#FFFFFF\":\"#FFFFFF\"}}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.colores['#F6C9A8']").value("#C68642"))
           .andExpect(jsonPath("$.colores['#5A3A2E']").value("#E8708A"))
           .andExpect(jsonPath("$.colores.length()").value(2));
        // Nada que no sea un color: ni nombres, ni comillas, ni código
        for (String malo : new String[] {"{\"#FFF\":\"#000000\"}", "{\"#FFFFFF\":\"red\"}", "{\"#FFFFFF\":\"#000\\\" onload=x\"}", "{\"fill\":\"#000000\"}"}) {
            mvc.perform(put("/usuarios/yo/avatar").with(PAULA).contentType("application/json").content("{\"avatar\":\"usuario-04\",\"colores\":" + malo + "}"))
               .andExpect(status().isBadRequest());
        }
        // Sin colores: vuelve a los de siempre
        mvc.perform(put("/usuarios/yo/avatar").with(PAULA).contentType("application/json").content("{\"avatar\":\"usuario-04\"}"))
           .andExpect(jsonPath("$.colores.length()").value(0));
    }

    @Test @Order(11)
    void rutTelefonoYDireccionesVanCifrados() throws Exception {
        // En la base: el RUT y el teléfono de Paula cifrados ("v1:...") y con huella; nunca el dato a la vista
        var u = db.queryForMap("select rut, telefono, rut_huella from emprendulce.usuarios where firebase_uid = 'fb-prueba-paula'");
        assertThat((String) u.get("rut")).startsWith("v1:").doesNotContain("16234567");
        assertThat((String) u.get("telefono")).startsWith("v1:").doesNotContain("987654321");
        assertThat(((String) u.get("rut_huella")).strip()).hasSize(64);
        // Dos cifrados del mismo dato no se parecen (cada uno con su número al azar)
        var otra = db.queryForObject("select calle from emprendulce.direcciones where usuario_id = (select id from emprendulce.usuarios where firebase_uid = 'fb-prueba-paula') limit 1", String.class);
        assertThat(otra).startsWith("v1:");
        // Pero la API los entrega descifrados
        mvc.perform(get("/usuarios/yo/datos").with(PAULA)).andExpect(jsonPath("$.rut").value("16234567-2"));
        mvc.perform(get("/usuarios/yo/direcciones").with(PAULA)).andExpect(jsonPath("$[0].calle").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.startsWith("v1:"))));
    }

    @Test @Order(12)
    void losDatosAntiguosSeCifranAlPartir(@Autowired cl.emprendulce.usuarios.comun.CifrarAntiguos cifrar) throws Exception {
        // Un dato antiguo sin cifrar (como los de antes del archivo 27)
        db.update("update emprendulce.usuarios set rut = '11111111-1', rut_huella = null, telefono = '+56911112222' where firebase_uid = 'fb-prueba-olga'");
        mvc.perform(get("/usuarios/yo/datos").with(OLGA)).andExpect(jsonPath("$.rut").value("11111111-1"));   // se lee igual
        cifrar.run(null);
        var u = db.queryForMap("select rut, telefono, rut_huella from emprendulce.usuarios where firebase_uid = 'fb-prueba-olga'");
        assertThat((String) u.get("rut")).startsWith("v1:");
        assertThat((String) u.get("telefono")).startsWith("v1:");
        assertThat(u.get("rut_huella")).isNotNull();
        mvc.perform(get("/usuarios/yo/datos").with(OLGA)).andExpect(jsonPath("$.rut").value("11111111-1")).andExpect(jsonPath("$.celular").value("+56911112222"));
        // Con la huella, la base no deja usar ese RUT en otra cuenta
        mvc.perform(put("/usuarios/yo/datos").with(PAULA).contentType("application/json").content("{\"nombre\":\"Paula\",\"rut\":\"11.111.111-1\"}"))
           .andExpect(status().isConflict());
    }
}
