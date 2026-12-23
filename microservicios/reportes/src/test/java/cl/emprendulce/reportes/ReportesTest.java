package cl.emprendulce.reportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Panel del admin contra PostgreSQL y Redis de verdad. Al terminar deja las reseñas y pastelerías como estaban. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prueba")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ReportesTest {

    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate db;

    static List<Map<String, Object>> resenasAntes;
    static List<Map<String, Object>> pasteleriasAntes;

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
    RequestPostProcessor admin() { return como("fb-admin-001"); }

    @BeforeAll
    static void guardar(@Autowired JdbcTemplate d, @Autowired StringRedisTemplate r) {
        resenasAntes = d.queryForList("select id, estado::text estado, motivo_reporte, reportada_por, reportada_en, revisada_por from emprendulce.resenas");
        pasteleriasAntes = d.queryForList("select id, estado::text estado, verificada from emprendulce.pastelerias");
        r.delete(r.keys("ed:reportes:*"));
    }

    @AfterAll
    static void restaurar(@Autowired JdbcTemplate d) {
        for (var x : resenasAntes) {
            d.update("update emprendulce.resenas set estado = ?::emprendulce.estado_resena, motivo_reporte = ?, reportada_por = ?, reportada_en = ?, revisada_por = ? where id = ?",
                    x.get("estado"), x.get("motivo_reporte"), x.get("reportada_por"), x.get("reportada_en"), x.get("revisada_por"), x.get("id"));
        }
        for (var x : pasteleriasAntes) {
            d.update("update emprendulce.pastelerias set estado = ?::emprendulce.estado_pasteleria, verificada = ? where id = ?", x.get("estado"), x.get("verificada"), x.get("id"));
        }
    }

    @Test @Order(1)
    void soloElAdmin() throws Exception {
        mvc.perform(get("/reportes/admin/resumen")).andExpect(status().isUnauthorized());
        for (String ruta : List.of("/reportes/admin/resumen", "/reportes/admin/comisiones", "/reportes/admin/pastelerias", "/reportes/admin/resenas")) {
            mvc.perform(get(ruta).with(como("fb-rosa-002"))).andExpect(status().isForbidden());
        }
    }

    @Test @Order(2)
    void resumenDelMes() throws Exception {
        mvc.perform(get("/reportes/admin/resumen").with(admin()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.ventasPorSemana", hasSize(6)))
           .andExpect(jsonPath("$.pasteleriasActivas").value(greaterThanOrEqualTo(4)))
           .andExpect(jsonPath("$.resenasReportadas").value(greaterThanOrEqualTo(1)))
           .andExpect(jsonPath("$.ventasMes").isNumber())
           .andExpect(jsonPath("$.resumenMiga").value(containsString("reseña")));
    }

    @Test @Order(3)
    void comisiones() throws Exception {
        mvc.perform(get("/reportes/admin/comisiones?periodo=anio").with(admin()))
           .andExpect(status().isOk()).andExpect(jsonPath("$.periodo").value("anio"))
           .andExpect(jsonPath("$.totales.ventas").isNumber()).andExpect(jsonPath("$.categorias").isArray());
        mvc.perform(get("/reportes/admin/comisiones?periodo=siglo").with(admin())).andExpect(status().isBadRequest());
    }

    @Test @Order(4)
    void pasteleriasVerificarYSuspender() throws Exception {
        mvc.perform(get("/reportes/admin/pastelerias?q=ROSA").with(admin()))
           .andExpect(jsonPath("$", hasSize(1))).andExpect(jsonPath("$[0].slug").value("dona-rosa")).andExpect(jsonPath("$[0].duena").value("Rosa Muñoz"));
        String nube = db.queryForObject("select id::text from emprendulce.pastelerias where slug = 'dulce-nube'", String.class);
        mvc.perform(patch("/reportes/admin/pastelerias/" + nube).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"suspendida\"}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("suspendida"));
        mvc.perform(get("/reportes/admin/pastelerias?estado=suspendida").with(admin())).andExpect(jsonPath("$[*].slug", hasItem("dulce-nube")));
        mvc.perform(patch("/reportes/admin/pastelerias/" + nube).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"activa\",\"verificada\":true}"))
           .andExpect(jsonPath("$.estado").value("activa")).andExpect(jsonPath("$.verificada").value(true));
        mvc.perform(patch("/reportes/admin/pastelerias/" + nube).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"vacaciones\"}"))
           .andExpect(status().isBadRequest());
        mvc.perform(patch("/reportes/admin/pastelerias/00000000-0000-0000-0000-00000000ffff").with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"verificada\":true}"))
           .andExpect(status().isNotFound());
    }

    @Test @Order(5)
    void reportarYModerarResenas() throws Exception {
        var camila = como("fb-camila-003");
        // Una reseña publicada y sin reportar de Lila Vegana
        String id = db.queryForObject("""
                select r.id::text from emprendulce.resenas r join emprendulce.pastelerias pa on pa.id = r.pasteleria_id
                where pa.slug = 'lila-vegana' and r.estado = 'publicada' and r.reportada_en is null limit 1""", String.class);
        int totalAntes = db.queryForObject("select total_resenas from emprendulce.pastelerias where slug = 'lila-vegana'", Integer.class);

        mvc.perform(post("/reportes/resenas/" + id + "/reportar").with(camila).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Porque sí\"}"))
           .andExpect(status().isBadRequest());
        mvc.perform(post("/reportes/resenas/" + id + "/reportar").with(camila).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Publicidad\"}"))
           .andExpect(status().isNoContent());
        // Reportada no es escondida: sigue publicada y contando en las estrellas
        assertThat(db.queryForObject("select estado::text from emprendulce.resenas where id = ?::uuid", String.class, id)).isEqualTo("publicada");
        mvc.perform(get("/reportes/admin/resenas").with(admin()))
           .andExpect(jsonPath("$[?(@.id == '" + id + "')].motivo_reporte").value(hasItem("Publicidad")))
           .andExpect(jsonPath("$[?(@.id == '" + id + "')].autora").value(hasItem(not(containsString(" ")))));

        // Ocultar: deja de contar en las estrellas
        mvc.perform(patch("/reportes/admin/resenas/" + id).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"accion\":\"ocultar\"}"))
           .andExpect(status().isNoContent());
        assertThat(db.queryForObject("select total_resenas from emprendulce.pastelerias where slug = 'lila-vegana'", Integer.class)).isEqualTo(totalAntes - 1);
        mvc.perform(patch("/reportes/admin/resenas/" + id).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"accion\":\"ocultar\"}"))
           .andExpect(status().isNotFound());

        // Mantener otra: sigue publicada y ya no se puede volver a reportar
        String otra = db.queryForObject("select id::text from emprendulce.resenas where reportada_en is not null and estado = 'publicada' limit 1", String.class);
        mvc.perform(patch("/reportes/admin/resenas/" + otra).with(admin()).contentType(MediaType.APPLICATION_JSON).content("{\"accion\":\"mantener\"}"))
           .andExpect(status().isNoContent());
        mvc.perform(post("/reportes/resenas/" + otra + "/reportar").with(camila).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Otro\"}"))
           .andExpect(status().isNoContent());
        assertThat(db.queryForObject("select reportada_en is null from emprendulce.resenas where id = ?::uuid", Boolean.class, otra)).isTrue();
    }

    @Test @Order(6)
    void maximoDeReportesAlDia() throws Exception {
        var andrea = como("fb-andrea-004");
        String id = db.queryForObject("select id::text from emprendulce.resenas where estado = 'publicada' limit 1", String.class);
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/reportes/resenas/" + id + "/reportar").with(andrea).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Otro\"}"));
        }
        mvc.perform(post("/reportes/resenas/" + id + "/reportar").with(andrea).contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Otro\"}"))
           .andExpect(status().isTooManyRequests());
    }
}
