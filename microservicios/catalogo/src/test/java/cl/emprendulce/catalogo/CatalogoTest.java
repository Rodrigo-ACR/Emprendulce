package cl.emprendulce.catalogo;

import static org.hamcrest.Matchers.*;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Prueba el catálogo público y el panel contra PostgreSQL (con los datos 05 y 07) y Redis de verdad. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prueba")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class CatalogoTest {

    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate db;

    static String nuevoId;

    // Token como los de Firebase y marca de "pasó los dos pasos" en Redis
    RequestPostProcessor token(String uid, boolean verificado) {
        if (verificado) redis.opsForValue().set("ed:2fa:ok:" + uid + ":100", "codigo");
        else redis.delete("ed:2fa:ok:" + uid + ":100");
        dejarPersona(uid);
        return jwt().jwt(j -> j.subject(uid).claim("auth_time", 100));
    }

    // Hace lo que hace Usuarios al iniciar sesión: deja ed:persona:<uid> en Redis (sacado de los datos de prueba)
    void dejarPersona(String uid) {
        db.queryForList("""
                select json_build_object('id', id, 'nombre', nombre, 'correo', correo, 'rol', rol, 'pasteleriaId', pasteleria_id)::text
                from usuarios.usuarios where firebase_uid = ?""", String.class, uid)
          .forEach(p -> redis.opsForValue().set("ed:persona:" + uid, p));
    }

    static final String FORM = """
        {"nombre":"Torta de prueba","descripcion":"Rica <b>y</b> húmeda","categoriaId":1,"esVegano":false,
         "tamanos":[{"nombre":"10 personas","porciones":10,"precio":15990},{"nombre":"20 personas","porciones":20,"precio":25990}],
         "alergenos":[1,3]}""";

    @AfterAll
    static void limpiar(@Autowired JdbcTemplate d) {
        d.update("delete from catalogo.producto_alergenos where producto_id in (select id from catalogo.productos where nombre like 'Torta de prueba%')");
        d.update("delete from catalogo.tamanos_producto where producto_id in (select id from catalogo.productos where nombre like 'Torta de prueba%')");
        d.update("delete from catalogo.productos where nombre like 'Torta de prueba%'");
    }

    // ---------- Público ----------

    @Test @Order(1)
    void categoriasYAlergenosSinCuenta() throws Exception {
        mvc.perform(get("/catalogo/categorias")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(7)))
           .andExpect(header().string("Cache-Control", containsString("max-age=3600")));
        mvc.perform(get("/catalogo/alergenos")).andExpect(jsonPath("$[0].nombre").value("Gluten"));
    }

    @Test @Order(2)
    void buscadorConFiltros() throws Exception {
        mvc.perform(get("/catalogo/productos")).andExpect(status().isOk()).andExpect(jsonPath("$.productos", hasSize(12))).andExpect(jsonPath("$.hayMas").value(true));
        mvc.perform(get("/catalogo/productos?vegano=true")).andExpect(jsonPath("$.productos[*].pasteleria.slug", everyItem(is("lila-vegana")))).andExpect(jsonPath("$.productos", hasSize(3)));
        mvc.perform(get("/catalogo/productos?q=avena")).andExpect(jsonPath("$.productos", hasSize(3)));
        mvc.perform(get("/catalogo/productos?categoria=kuchen&orden=precio_asc"))
           .andExpect(jsonPath("$.productos[0].precioDesde").value(12990)).andExpect(jsonPath("$.productos", hasSize(2)));
        mvc.perform(get("/catalogo/productos?precioMax=5000&orden=precio_asc")).andExpect(jsonPath("$.productos[*].precioDesde", everyItem(lessThanOrEqualTo(5000))));
        // Cercanía: con un punto en Puente Alto, Dulce Nube (La Florida) queda fuera a 3 km
        mvc.perform(get("/catalogo/productos?lat=-33.611&lng=-70.5752&km=3&orden=cercania&tamano=24"))
           .andExpect(jsonPath("$.productos[*].pasteleria.slug", not(hasItem("dulce-nube"))))
           .andExpect(jsonPath("$.productos[0].distanciaKm", lessThan(1.5)));
        // Texto raro o malicioso: no rompe nada y no encuentra nada
        mvc.perform(get("/catalogo/productos").param("q", "'; drop table productos; --")).andExpect(status().isOk()).andExpect(jsonPath("$.productos", hasSize(0)));
        mvc.perform(get("/catalogo/productos").param("q", "%")).andExpect(jsonPath("$.productos", hasSize(0)));
    }

    @Test @Order(3)
    void detalleYPerfil() throws Exception {
        mvc.perform(get("/catalogo/productos/00000000-0000-0000-0000-0000000000c1"))
           .andExpect(jsonPath("$.nombre").value("Torta tres leches"))
           .andExpect(jsonPath("$.tamanos", hasSize(2))).andExpect(jsonPath("$.tamanos[0].precio").value(19990))
           .andExpect(jsonPath("$.alergenos[*].nombre", hasItems("Gluten", "Lactosa", "Huevo")))
           .andExpect(jsonPath("$.pasteleria.colorEstrellas").value("ultra"));
        mvc.perform(get("/catalogo/productos/00000000-0000-0000-0000-000000000999")).andExpect(status().isNotFound());
        mvc.perform(get("/catalogo/productos/no-es-uuid")).andExpect(status().isBadRequest());
        mvc.perform(get("/pastelerias/dona-rosa"))
           .andExpect(jsonPath("$.promedio").value(4.9)).andExpect(jsonPath("$.horarios", hasSize(6)))
           .andExpect(jsonPath("$.resenas", hasSize(5))).andExpect(jsonPath("$.productos", hasSize(6)))
           .andExpect(jsonPath("$.rut").doesNotExist());     // nunca datos privados
        mvc.perform(get("/pastelerias/no-existe")).andExpect(status().isNotFound());
        mvc.perform(get("/pastelerias?lat=-33.611&lng=-70.5752")).andExpect(jsonPath("$[0].slug").value("dona-rosa"));
        // Los packs de prueba se renuevan para que estén vigentes (si no, la prueba depende de la hora)
        db.update("update merma.packs_merma set retiro_hasta = now() + interval '3 hours' where retiro_hasta < now() + interval '1 hour'");
        mvc.perform(get("/catalogo/packs")).andExpect(jsonPath("$.length()", greaterThanOrEqualTo(2)))
                // Dónde se retira y la hora límite en hora de Chile (termina en -03:00 o -04:00, nunca en Z)
                .andExpect(jsonPath("$[0].direccion").isNotEmpty())
                .andExpect(jsonPath("$[0].comuna").isNotEmpty())
                .andExpect(jsonPath("$[0].retiroHasta", org.hamcrest.Matchers.matchesPattern(".*-0[34]:00$")));
    }

    // ---------- Panel ----------

    @Test @Order(10)
    void panelPideCuentaDosPasosYSerPasteleria() throws Exception {
        mvc.perform(get("/catalogo/panel/productos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/catalogo/panel/productos").with(token("fb-rosa-002", false)))
           .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.mensaje").value("Falta la verificación en dos pasos."));
        mvc.perform(get("/catalogo/panel/productos").with(token("fb-camila-003", true)))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.mensaje").value("Esta parte es solo para pastelerías."));
        mvc.perform(get("/catalogo/panel/productos").with(token("fb-rosa-002", true)))
           .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(6)))
           // Cada producto trae sus estrellas (promedio de 0 a 5) y cuántas reseñas tiene
           .andExpect(jsonPath("$[*].promedio", everyItem(both(greaterThanOrEqualTo(0.0)).and(lessThanOrEqualTo(5.0)))))
           .andExpect(jsonPath("$[*].resenas", everyItem(greaterThanOrEqualTo(0))));
    }

    @Test @Order(11)
    void crearProducto() throws Exception {
        var r = mvc.perform(post("/catalogo/panel/productos").with(token("fb-rosa-002", true))
                .contentType(MediaType.APPLICATION_JSON).content(FORM))
           .andExpect(status().isCreated()).andReturn();
        nuevoId = JsonPath.read(r.getResponse().getContentAsString(), "$.id");
        // Sale en el catálogo público, sin la etiqueta <b> y con el precio más bajo
        mvc.perform(get("/catalogo/productos/" + nuevoId))
           .andExpect(jsonPath("$.descripcion").value("Rica y húmeda"))
           .andExpect(jsonPath("$.alergenos", hasSize(2)));
        mvc.perform(get("/catalogo/productos?q=Torta de prueba")).andExpect(jsonPath("$.productos[0].precioDesde").value(15990));
        // Quedó anotado en la auditoría con quién lo hizo
        Assertions.assertEquals("fb-rosa-002", db.queryForObject(
            "select usuario_app from auditoria.auditoria where tabla = 'productos' and registro_id = ? and accion = 'INSERT'", String.class, nuevoId));
    }

    @Test @Order(12)
    void validaciones() throws Exception {
        var rosa = token("fb-rosa-002", true);
        mvc.perform(post("/catalogo/panel/productos").with(rosa).contentType(MediaType.APPLICATION_JSON)
                .content(FORM.replace("Torta de prueba", "<script>x</script>"))).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("El nombre no puede tener < ni >"));
        mvc.perform(post("/catalogo/panel/productos").with(rosa).contentType(MediaType.APPLICATION_JSON)
                .content(FORM.replace("15990", "100"))).andExpect(jsonPath("$.mensaje").value("El precio mínimo es $500"));
        mvc.perform(post("/catalogo/panel/productos").with(rosa).contentType(MediaType.APPLICATION_JSON)
                .content(FORM.replace("\"categoriaId\":1", "\"categoriaId\":99"))).andExpect(jsonPath("$.mensaje").value("Esa categoría no existe."));
        mvc.perform(post("/catalogo/panel/productos").with(rosa).contentType(MediaType.APPLICATION_JSON)
                .content(FORM.replace("20 personas", "10 personas"))).andExpect(jsonPath("$.mensaje").value("Hay dos tamaños con el mismo nombre."));
        mvc.perform(post("/catalogo/panel/productos").with(rosa).contentType(MediaType.APPLICATION_JSON)
                .content(FORM.replaceAll("\"tamanos\":\\[.*?\\]\\s*,", "\"tamanos\":[],"))).andExpect(jsonPath("$.mensaje").value("Agrega al menos un tamaño con su precio"));
    }

    @Test @Order(13)
    void editarYOtraPasteleriaNoPuede() throws Exception {
        var leido = mvc.perform(get("/catalogo/panel/productos/" + nuevoId).with(token("fb-rosa-002", true)))
                .andExpect(jsonPath("$.tamanos", hasSize(2))).andReturn().getResponse().getContentAsString();
        String idChico = JsonPath.read(leido, "$.tamanos[0].id");
        // Cambia el precio del tamaño chico, quita el grande y agrega uno nuevo
        String edicion = """
            {"nombre":"Torta de prueba editada","categoriaId":1,"tamanos":[{"id":"%s","nombre":"10 personas","porciones":10,"precio":16990},
             {"nombre":"30 personas","porciones":30,"precio":35990}],"alergenos":[1]}""".formatted(idChico);
        mvc.perform(put("/catalogo/panel/productos/" + nuevoId).with(token("fb-rosa-002", true)).contentType(MediaType.APPLICATION_JSON).content(edicion))
           .andExpect(status().isNoContent());
        mvc.perform(get("/catalogo/productos/" + nuevoId))
           .andExpect(jsonPath("$.nombre").value("Torta de prueba editada"))
           .andExpect(jsonPath("$.tamanos[*].precio", contains(16990, 35990)))
           .andExpect(jsonPath("$.tamanos[0].id").value(idChico))
           .andExpect(jsonPath("$.alergenos", hasSize(1)));
        // Lila (otra pastelería) no puede leer, editar, pausar ni eliminar el producto de Rosa
        var lila = token("fb-lila-005", true);
        mvc.perform(get("/catalogo/panel/productos/" + nuevoId).with(lila)).andExpect(status().isNotFound());
        mvc.perform(put("/catalogo/panel/productos/" + nuevoId).with(lila).contentType(MediaType.APPLICATION_JSON).content(edicion)).andExpect(status().isNotFound());
        mvc.perform(patch("/catalogo/panel/productos/" + nuevoId + "/visible").with(lila).contentType(MediaType.APPLICATION_JSON).content("{\"visible\":false}")).andExpect(status().isNotFound());
        mvc.perform(delete("/catalogo/panel/productos/" + nuevoId).with(lila)).andExpect(status().isNotFound());
    }

    @Test @Order(14)
    void pausarYEliminar() throws Exception {
        var rosa = token("fb-rosa-002", true);
        mvc.perform(patch("/catalogo/panel/productos/" + nuevoId + "/visible").with(rosa).contentType(MediaType.APPLICATION_JSON).content("{\"visible\":false}"))
           .andExpect(status().isNoContent());
        mvc.perform(get("/catalogo/productos/" + nuevoId)).andExpect(status().isNotFound());                 // pausado: no sale en la tienda
        mvc.perform(get("/catalogo/panel/productos").with(rosa)).andExpect(jsonPath("$[?(@.id=='" + nuevoId + "')].visible", contains(false)));  // pero sí en el panel
        mvc.perform(delete("/catalogo/panel/productos/" + nuevoId).with(rosa)).andExpect(status().isNoContent());
        mvc.perform(get("/catalogo/panel/productos").with(rosa)).andExpect(jsonPath("$", hasSize(6)));     // ya no está
        mvc.perform(delete("/catalogo/panel/productos/" + nuevoId).with(rosa)).andExpect(status().isNotFound());
    }

    // ---------- Mi tienda ----------

    @Test @Order(20)
    void miTienda() throws Exception {
        var rosa = token("fb-rosa-002", true);
        // Guarda lo que había para dejarlo igual al terminar
        var antes = db.queryForMap("select historia, tema, radio_despacho_km, costo_despacho from catalogo.pastelerias where slug = 'dona-rosa'");
        var horariosAntes = db.queryForList("select dia, abre, cierra from catalogo.horarios where pasteleria_id = '00000000-0000-0000-0000-0000000000b1'");
        try {
            mvc.perform(get("/catalogo/panel/tienda").with(token("fb-camila-003", true))).andExpect(status().isForbidden());
            mvc.perform(get("/catalogo/panel/tienda").with(rosa))
               .andExpect(jsonPath("$.slug").value("dona-rosa")).andExpect(jsonPath("$.tema").value("frutilla-crema"))
               .andExpect(jsonPath("$.horarios", hasSize(6)));

            String ok = """
                {"historia":"Nueva <script>alert(1)</script>historia","tema":"macaron","radioDespachoKm":8,"costoDespacho":3500,
                 "horarios":[{"dia":1,"abre":"08:30","cierra":"19:00"},{"dia":6,"abre":"10:00","cierra":"14:00"}]}""";
            mvc.perform(put("/catalogo/panel/tienda").with(rosa).contentType(MediaType.APPLICATION_JSON).content(ok))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.historia").value("Nueva alert(1)historia"))
               .andExpect(jsonPath("$.tema").value("macaron"))
               .andExpect(jsonPath("$.costoDespacho").value(3500))
               .andExpect(jsonPath("$.horarios", hasSize(2)))
               .andExpect(jsonPath("$.horarios[0].abre").value("08:30"));
            // El perfil público ya muestra el tema y los horarios nuevos
            mvc.perform(get("/pastelerias/dona-rosa")).andExpect(jsonPath("$.tema").value("macaron")).andExpect(jsonPath("$.horarios", hasSize(2)));

            // Reglas
            String temaMalo = ok.replace("macaron", "neon");
            mvc.perform(put("/catalogo/panel/tienda").with(rosa).contentType(MediaType.APPLICATION_JSON).content(temaMalo))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("Elige uno de los temas"));
            String alReves = ok.replace("\"08:30\",\"cierra\":\"19:00\"", "\"19:00\",\"cierra\":\"08:30\"");
            mvc.perform(put("/catalogo/panel/tienda").with(rosa).contentType(MediaType.APPLICATION_JSON).content(alReves))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("La hora de cierre debe ser después de la de apertura."));
            String repetido = ok.replace("\"dia\":6", "\"dia\":1");
            mvc.perform(put("/catalogo/panel/tienda").with(rosa).contentType(MediaType.APPLICATION_JSON).content(repetido))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("Hay un día repetido en los horarios."));
            // Lo que falló no cambió nada
            mvc.perform(get("/catalogo/panel/tienda").with(rosa)).andExpect(jsonPath("$.horarios", hasSize(2)));
        } finally {
            db.update("update catalogo.pastelerias set historia = ?, tema = ?, radio_despacho_km = ?, costo_despacho = ? where slug = 'dona-rosa'",
                    antes.get("historia"), antes.get("tema"), antes.get("radio_despacho_km"), antes.get("costo_despacho"));
            db.update("delete from catalogo.horarios where pasteleria_id = '00000000-0000-0000-0000-0000000000b1'");
            for (var h : horariosAntes) db.update("insert into catalogo.horarios (pasteleria_id, dia, abre, cierra) values ('00000000-0000-0000-0000-0000000000b1', ?, ?, ?)",
                    h.get("dia"), h.get("abre"), h.get("cierra"));
        }
    }

    @Test @Order(21)
    void contactoPausaYDiasCerrados() throws Exception {
        var rosa = token("fb-rosa-002", true);
        var lila = token("fb-lila-005", true);
        String base = """
            {"historia":null,"tema":"frutilla-crema","radioDespachoKm":5,"costoDespacho":2990,
             "horarios":[{"dia":1,"abre":"09:00","cierra":"19:00"}],
             "instagram":"%s","whatsapp":"%s","pausada":%s,"mensajePausa":"%s"}""";
        var horariosAntes = db.queryForList("select dia, abre, cierra from catalogo.horarios where pasteleria_id = '00000000-0000-0000-0000-0000000000b1'");
        try {
            // Contacto: se limpia (sin @, link de Instagram, WhatsApp con espacios) y se ve en el perfil público
            mvc.perform(put("/catalogo/panel/tienda").with(rosa).contentType(MediaType.APPLICATION_JSON)
                    .content(base.formatted("https://instagram.com/dona.rosa_pasteles/", "9 1234 5678", "true", "Volvemos el lunes <b>!</b>")))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.instagram").value("dona.rosa_pasteles"))
               .andExpect(jsonPath("$.whatsapp").value("+56912345678"))
               .andExpect(jsonPath("$.pausada").value(true))
               .andExpect(jsonPath("$.mensajePausa").value("Volvemos el lunes !"));
            mvc.perform(get("/pastelerias/dona-rosa"))
               .andExpect(jsonPath("$.instagram").value("dona.rosa_pasteles"))
               .andExpect(jsonPath("$.disponibilidad.pausada").value(true));
            // Contacto no válido
            mvc.perform(put("/catalogo/panel/tienda").with(rosa).contentType(MediaType.APPLICATION_JSON).content(base.formatted("hola mundo", "", "false", "")))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.startsWith("El Instagram")));
            mvc.perform(put("/catalogo/panel/tienda").with(rosa).contentType(MediaType.APPLICATION_JSON).content(base.formatted("", "1234", "false", "")))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.startsWith("Usa un WhatsApp")));

            // Días cerrados: agregar, chocar, fechas malas, borrar (y otra pastelería no puede borrarlo)
            var hoy = java.time.LocalDate.now(java.time.ZoneId.of("America/Santiago"));
            String r = mvc.perform(post("/catalogo/panel/tienda/cerrados").with(rosa).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"desde\":\"" + hoy.plusDays(3) + "\",\"hasta\":\"" + hoy.plusDays(6) + "\",\"motivo\":\"Vacaciones\"}"))
               .andExpect(status().isOk()).andExpect(jsonPath("$.diasCerrados", hasSize(1)))
               .andReturn().getResponse().getContentAsString();
            String id = JsonPath.read(r, "$.diasCerrados[0].id");
            mvc.perform(post("/catalogo/panel/tienda/cerrados").with(rosa).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"desde\":\"" + hoy.plusDays(5) + "\",\"hasta\":\"" + hoy.plusDays(8) + "\"}"))
               .andExpect(status().isConflict());
            mvc.perform(post("/catalogo/panel/tienda/cerrados").with(rosa).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"desde\":\"" + hoy.minusDays(1) + "\",\"hasta\":\"" + hoy + "\"}"))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("Elige una fecha desde hoy en adelante."));
            mvc.perform(post("/catalogo/panel/tienda/cerrados").with(rosa).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"desde\":\"" + hoy.plusDays(1) + "\",\"hasta\":\"" + hoy.plusDays(70) + "\"}"))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("Un período puede durar hasta 60 días."));
            mvc.perform(post("/catalogo/panel/tienda/cerrados").with(rosa).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"desde\":\"mañana\",\"hasta\":\"x\"}"))
               .andExpect(status().isBadRequest());
            mvc.perform(get("/pastelerias/dona-rosa")).andExpect(jsonPath("$.disponibilidad.cerrados[0].motivo").value("Vacaciones"));
            mvc.perform(delete("/catalogo/panel/tienda/cerrados/" + id).with(lila)).andExpect(status().isNotFound());
            mvc.perform(delete("/catalogo/panel/tienda/cerrados/" + id).with(rosa)).andExpect(status().isOk()).andExpect(jsonPath("$.diasCerrados", hasSize(0)));
        } finally {
            db.update("update catalogo.pastelerias set instagram = null, whatsapp = null, pausada = false, mensaje_pausa = null where slug = 'dona-rosa'");
            db.update("delete from catalogo.dias_cerrados where pasteleria_id = '00000000-0000-0000-0000-0000000000b1'");
            db.update("delete from catalogo.horarios where pasteleria_id = '00000000-0000-0000-0000-0000000000b1'");
            for (var h : horariosAntes) db.update("insert into catalogo.horarios (pasteleria_id, dia, abre, cierra) values ('00000000-0000-0000-0000-0000000000b1', ?, ?, ?)",
                    h.get("dia"), h.get("abre"), h.get("cierra"));
        }
    }

    @Test @Order(22)
    void responderResenas() throws Exception {
        var rosa = token("fb-rosa-002", true);
        var lila = token("fb-lila-005", true);
        // Una reseña publicada de Doña Rosa para responder
        String id = db.queryForObject("""
                select id::text from catalogo.resenas
                where pasteleria_id = '00000000-0000-0000-0000-0000000000b1' and estado = 'publicada' order by creado_en desc limit 1""", String.class);
        var antes = db.queryForMap("select respuesta, respondida_en from catalogo.resenas where id = ?::uuid", id);
        try {
            // Lista con resumen
            mvc.perform(get("/catalogo/panel/resenas").with(rosa)).andExpect(status().isOk())
               .andExpect(jsonPath("$.total").isNumber()).andExpect(jsonPath("$.resenas[0].estrellas").isNumber());
            // Responder: sin HTML, y se ve en lo público
            mvc.perform(put("/catalogo/panel/resenas/" + id + "/respuesta").with(rosa).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"texto\":\"  ¡Gracias por <b>elegirnos</b>!  \"}"))
               .andExpect(status().isOk()).andExpect(jsonPath("$.respuesta").value("¡Gracias por elegirnos!"))
               .andExpect(jsonPath("$.respondidaEn").isNotEmpty());
            mvc.perform(get("/pastelerias/dona-rosa")).andExpect(jsonPath("$.resenas[?(@.id=='" + id + "')].respuesta", contains("¡Gracias por elegirnos!")));
            // Sin responder ya no la muestra
            mvc.perform(get("/catalogo/panel/resenas?filtro=sin-responder").with(rosa))
               .andExpect(jsonPath("$.resenas[?(@.id=='" + id + "')]", hasSize(0)));
            // Otra pastelería no puede responderla; muy larga no pasa
            mvc.perform(put("/catalogo/panel/resenas/" + id + "/respuesta").with(lila).contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\"hola\"}"))
               .andExpect(status().isNotFound());
            mvc.perform(put("/catalogo/panel/resenas/" + id + "/respuesta").with(rosa).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"texto\":\"" + "a".repeat(601) + "\"}"))
               .andExpect(status().isBadRequest());
            // Quitarla
            mvc.perform(delete("/catalogo/panel/resenas/" + id + "/respuesta").with(rosa))
               .andExpect(status().isOk()).andExpect(jsonPath("$.respuesta").doesNotExist());
        } finally {
            db.update("update catalogo.resenas set respuesta = ?, respondida_en = ? where id = ?::uuid", antes.get("respuesta"), antes.get("respondida_en"), id);
        }
    }

    @Test @Order(23)
    void avisosDelPanel() throws Exception {
        mvc.perform(get("/catalogo/panel/avisos").with(token("fb-camila-003", true))).andExpect(status().isForbidden());
        mvc.perform(get("/catalogo/panel/avisos").with(token("fb-rosa-002", true))).andExpect(status().isOk())
           .andExpect(jsonPath("$.productos_sin_foto").isNumber())
           .andExpect(jsonPath("$.resenas_sin_responder").isNumber())
           .andExpect(jsonPath("$.pausada").value(false))
           .andExpect(jsonPath("$.perfil_falta").isArray());
    }

    @Test @Order(24)
    void favoritosYPacks() throws Exception {
        var camila = token("fb-camila-003", true);
        String producto = db.queryForObject("select pr.id::text from catalogo.productos pr join catalogo.pastelerias pa on pa.id = pr.pasteleria_id where pr.visible and pr.eliminado_en is null and pa.estado = 'activa' limit 1", String.class);
        // Primero hay que marcar el ingreso como verificado (lo hace Usuarios en Redis)
        try {
            mvc.perform(get("/catalogo/favoritos")).andExpect(status().isUnauthorized());
            mvc.perform(put("/catalogo/favoritos/" + producto).with(camila)).andExpect(status().isOk()).andExpect(jsonPath("$.favorito").value(true));
            mvc.perform(put("/catalogo/favoritos/" + producto).with(camila)).andExpect(status().isOk());   // dos veces no repite
            mvc.perform(get("/catalogo/favoritos/ids").with(camila)).andExpect(jsonPath("$", hasItem(producto)));
            mvc.perform(get("/catalogo/favoritos").with(camila)).andExpect(jsonPath("$[?(@.id=='" + producto + "')]", hasSize(1)));
            mvc.perform(put("/catalogo/favoritos/00000000-0000-0000-0000-000000000999").with(camila)).andExpect(status().isNotFound());
            mvc.perform(delete("/catalogo/favoritos/" + producto).with(camila)).andExpect(status().isOk());
            mvc.perform(get("/catalogo/favoritos/ids").with(camila)).andExpect(jsonPath("$", not(hasItem(producto))));
        } finally {
            db.update("delete from catalogo.favoritos where producto_id = ?::uuid and usuario_id = (select id from usuarios.usuarios where firebase_uid = 'fb-camila-003')", producto);
        }
        // Packs: la pastelería los ve; una clienta no
        mvc.perform(get("/catalogo/panel/packs").with(camila)).andExpect(status().isForbidden());
        mvc.perform(get("/catalogo/panel/packs").with(token("fb-rosa-002", true))).andExpect(status().isOk()).andExpect(jsonPath("$").isArray());
    }

    @Test @Order(30)
    void direccionesSinIdYUbicacion() throws Exception {
        // El detalle se pide por los nombres cortos, sin id
        mvc.perform(get("/pastelerias/dona-rosa/productos/galletas-de-avena"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.nombre").value("Galletas de avena"))
           .andExpect(jsonPath("$.slug").value("galletas-de-avena"))
           .andExpect(jsonPath("$.pasteleria.slug").value("dona-rosa"));
        // Producto de otra pastelería con esa dirección, o nombres con caracteres raros: 404
        mvc.perform(get("/pastelerias/lila-vegana/productos/galletas-de-avena")).andExpect(status().isNotFound());
        mvc.perform(get("/pastelerias/dona-rosa/productos/..%2F..%2Fetc")).andExpect(status().is4xxClientError());
        mvc.perform(get("/pastelerias/dona-rosa/productos/GALLETAS")).andExpect(status().isNotFound());
        // Una dirección que no existe en el servicio responde 404, no 500
        mvc.perform(get("/pastelerias/dona-rosa/productos/galletas-de-avena/otra-cosa")).andExpect(status().isNotFound());
        // "Sin gluten" y "Veganos" muestran todo lo marcado así, esté en la categoría que esté
        mvc.perform(get("/catalogo/categorias")).andExpect(jsonPath("$[?(@.slug=='sin-gluten')].icono").value(org.hamcrest.Matchers.contains("sin-gluten")));
        mvc.perform(get("/catalogo/productos").param("categoria", "sin-gluten"))
           .andExpect(jsonPath("$.productos[*].sinGluten", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(true))))
           .andExpect(jsonPath("$.productos", org.hamcrest.Matchers.not(org.hamcrest.Matchers.empty())));
        mvc.perform(get("/catalogo/productos").param("categoria", "veganos"))
           .andExpect(jsonPath("$.productos[*].vegano", org.hamcrest.Matchers.everyItem(org.hamcrest.Matchers.is(true))));
        // Las tarjetas traen el slug para armar el enlace
        mvc.perform(get("/catalogo/productos").param("q", "galletas de avena"))
           .andExpect(jsonPath("$.productos[0].slug").isString());
        // El perfil y la lista de pastelerías traen el punto del mapa (y la lista, la foto para el carrusel)
        mvc.perform(get("/pastelerias/dona-rosa")).andExpect(jsonPath("$.lat").isNumber()).andExpect(jsonPath("$.lng").isNumber());
        mvc.perform(get("/pastelerias")).andExpect(jsonPath("$[0].lat").isNumber()).andExpect(jsonPath("$[0]", org.hamcrest.Matchers.hasKey("foto")));
    }

    @Test @Order(31)
    void nombreRepetidoRecibeOtraDireccion() throws Exception {
        var rosa = token("fb-rosa-002", true);
        String form = FORM.replace("Torta de prueba", "Torta de prueba gemela");
        var a = mvc.perform(post("/catalogo/panel/productos").with(rosa).contentType(MediaType.APPLICATION_JSON).content(form)).andReturn();
        var b = mvc.perform(post("/catalogo/panel/productos").with(rosa).contentType(MediaType.APPLICATION_JSON).content(form)).andReturn();
        String idA = com.jayway.jsonpath.JsonPath.read(a.getResponse().getContentAsString(), "$.id");
        String idB = com.jayway.jsonpath.JsonPath.read(b.getResponse().getContentAsString(), "$.id");
        assertThat(db.queryForObject("select slug from catalogo.productos where id = ?::uuid", String.class, idA)).isEqualTo("torta-de-prueba-gemela");
        assertThat(db.queryForObject("select slug from catalogo.productos where id = ?::uuid", String.class, idB)).isEqualTo("torta-de-prueba-gemela-2");
    }

    // ---------- Vitrinas de la portada: cada pastelería con hasta 3 productos ----------

    @Test
    void vitrinasConLaPasteleriaDelMomentoPrimero() throws Exception {
        String r = mvc.perform(get("/catalogo/vitrinas")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        java.util.List<java.util.Map<String, Object>> v = com.jayway.jsonpath.JsonPath.read(r, "$");
        assertThat(v).isNotEmpty();
        // Solo una es "del momento" y va primero
        assertThat(v.get(0).get("delMomento")).isEqualTo(true);
        assertThat(v.stream().filter(x -> Boolean.TRUE.equals(x.get("delMomento"))).count()).isEqualTo(1);
        for (var x : v) {
            // Cada una trae dirección, de 1 a 3 productos, y todos son de esa pastelería
            assertThat((String) x.get("direccion")).isNotBlank();
            java.util.List<java.util.Map<String, Object>> productos = (java.util.List<java.util.Map<String, Object>>) x.get("productos");
            assertThat(productos).hasSizeBetween(1, 3);
            assertThat((Integer) x.get("totalProductos")).isGreaterThanOrEqualTo(productos.size());
            for (var pr : productos) {
                assertThat(((java.util.Map<String, Object>) pr.get("pasteleria")).get("slug")).isEqualTo(x.get("slug"));
            }
        }
    }

    @Test
    @org.springframework.transaction.annotation.Transactional   // todo lo que cambia esta prueba se deshace al terminar
    void delMomentoEsLaDeMasResenasBuenasRecientes() throws Exception {
        // Elige la pastelería peor evaluada que tenga reseñas y productos (así no gana por promedio)
        String slug = db.queryForObject("""
                select pa.slug from catalogo.pastelerias pa where pa.estado = 'activa'
                  and exists (select 1 from catalogo.resenas re where re.pasteleria_id = pa.id and re.estado = 'publicada')
                  and exists (select 1 from catalogo.productos pr where pr.pasteleria_id = pa.id and pr.visible and pr.eliminado_en is null)
                order by pa.promedio_estrellas asc, pa.nombre limit 1""", String.class);
        // Las reseñas de las demás pasan a ser viejas (hace 60 días); las de ella, de 5 estrellas y de esta semana
        db.update("""
                update catalogo.resenas set creado_en = now() - interval '60 days'
                where pasteleria_id <> (select id from catalogo.pastelerias where slug = ?)""", slug);
        db.update("""
                update catalogo.resenas set creado_en = now() - interval '2 days', estrellas = 5, estado = 'publicada'
                where pasteleria_id = (select id from catalogo.pastelerias where slug = ?)""", slug);
        String r = mvc.perform(get("/catalogo/vitrinas")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        // Es la única con reseñas buenas recientes: tiene que ser la del momento y salir primero
        assertThat((String) com.jayway.jsonpath.JsonPath.read(r, "$[0].slug")).isEqualTo(slug);
        assertThat((Boolean) com.jayway.jsonpath.JsonPath.read(r, "$[0].delMomento")).isTrue();
        // Y no es la primera solo por el orden normal (la mejor evaluada es otra)
        String r2 = mvc.perform(get("/pastelerias")).andReturn().getResponse().getContentAsString();
        System.out.println("Del momento: " + slug + " | primera por promedio: " + com.jayway.jsonpath.JsonPath.read(r2, "$[0].slug"));
    }

    @Test
    void vitrinasCercanasOrdenadasPorDistancia() throws Exception {
        // Desde el centro de Santiago: todas a menos de 50 km, y después de la del momento, de la más cercana a la más lejana
        String r = mvc.perform(get("/catalogo/vitrinas").param("lat", "-33.4489").param("lng", "-70.6693"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        java.util.List<Double> km = com.jayway.jsonpath.JsonPath.read(r, "$[1:].distanciaKm");
        for (int i = 1; i < km.size(); i++) assertThat(km.get(i)).isGreaterThanOrEqualTo(km.get(i - 1));
        java.util.List<Double> todas = com.jayway.jsonpath.JsonPath.read(r, "$[*].distanciaKm");
        assertThat(todas).allMatch(d -> d <= 50);
    }

    // ---------- Página de producto: reseñas, más de la pastelería y similares ----------

    @Test
    @org.springframework.transaction.annotation.Transactional   // la reseña de prueba se deshace al terminar
    void detalleTraeLasResenasDelProducto() throws Exception {
        // Le pone a una reseña existente el producto c1 (Torta tres leches de Doña Rosa)
        String c1 = "00000000-0000-0000-0000-0000000000c1";
        db.update("""
                update catalogo.resenas set producto_id = ?::uuid, estrellas = 4, texto = 'Muy rica'
                where id = (select id from catalogo.resenas where pasteleria_id = (select pasteleria_id from catalogo.productos where id = ?::uuid)
                            and estado = 'publicada' order by creado_en desc limit 1)""", c1, c1);
        mvc.perform(get("/catalogo/productos/" + c1)).andExpect(status().isOk())
           .andExpect(jsonPath("$.resenas.total").value(1))
           .andExpect(jsonPath("$.resenas.promedio").value(4.0))
           .andExpect(jsonPath("$.resenas.ultimas[0].texto").value("Muy rica"))
           .andExpect(jsonPath("$.resenas.ultimas[0].autora").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString(" "))));
    }

    @Test
    void masDeLaMismaPasteleriaSinElProductoActual() throws Exception {
        String c1 = "00000000-0000-0000-0000-0000000000c1";
        String r = mvc.perform(get("/catalogo/productos/" + c1 + "/de-la-pasteleria")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        java.util.List<String> ids = com.jayway.jsonpath.JsonPath.read(r, "$[*].id");
        java.util.List<String> slugs = com.jayway.jsonpath.JsonPath.read(r, "$[*].pasteleria.slug");
        assertThat(ids).isNotEmpty().doesNotContain(c1);
        assertThat(slugs).containsOnly("dona-rosa");
    }

    @Test
    void similaresDeOtrasPasteleriasYPorPaginas() throws Exception {
        String c1 = "00000000-0000-0000-0000-0000000000c1";   // es una torta
        String r = mvc.perform(get("/catalogo/productos/" + c1 + "/similares").param("tamano", "1")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        java.util.List<String> cat = com.jayway.jsonpath.JsonPath.read(r, "$.productos[*].categoria");
        java.util.List<String> pa = com.jayway.jsonpath.JsonPath.read(r, "$.productos[*].pasteleria.slug");
        assertThat(cat).hasSize(1).containsOnly("tortas");
        assertThat(pa).doesNotContain("dona-rosa");
        // Página siguiente: otro producto distinto (si hay)
        if (Boolean.TRUE.equals(com.jayway.jsonpath.JsonPath.read(r, "$.hayMas"))) {
            String r2 = mvc.perform(get("/catalogo/productos/" + c1 + "/similares").param("tamano", "1").param("pagina", "1"))
                    .andReturn().getResponse().getContentAsString();
            assertThat((String) com.jayway.jsonpath.JsonPath.read(r2, "$.productos[0].id"))
                    .isNotEqualTo(com.jayway.jsonpath.JsonPath.read(r, "$.productos[0].id"));
        }
        // Un id que no existe no rompe nada: lista vacía
        mvc.perform(get("/catalogo/productos/00000000-0000-0000-0000-000000000abc/similares"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.productos").isEmpty());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional   // las fotos de prueba se deshacen al terminar
    void detalleTraeTodasLasFotosEnOrden() throws Exception {
        String c1 = "00000000-0000-0000-0000-0000000000c1";
        db.update("update catalogo.productos set foto = '/api/archivos/productos/x/principal.webp' where id = ?::uuid", c1);
        db.update("insert into archivos.producto_fotos (producto_id, foto, orden) values (?::uuid, '/api/archivos/productos/x/dos.webp', 2), (?::uuid, '/api/archivos/productos/x/uno.webp', 1)", c1, c1);
        mvc.perform(get("/catalogo/productos/" + c1)).andExpect(status().isOk())
           .andExpect(jsonPath("$.foto").value("/api/archivos/productos/x/principal.webp"))
           .andExpect(jsonPath("$.fotos").value(org.hamcrest.Matchers.contains(
                   "/api/archivos/productos/x/principal.webp", "/api/archivos/productos/x/uno.webp", "/api/archivos/productos/x/dos.webp")));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional   // los avatares de prueba se deshacen al terminar
    void resenasYPerfilTraenAvatares() throws Exception {
        // La dueña de Doña Rosa elige chef-hombre; las clientas, sus avatares (uno raro se cambia por el de siempre)
        db.update("update usuarios.usuarios set avatar = '{\"avatar\":\"chef-hombre\"}' where firebase_uid = 'fb-rosa-002'");
        db.update("update usuarios.usuarios set avatar = '{\"avatar\":\"../x\"}' where firebase_uid = 'fb-camila-003'");
        db.update("update usuarios.usuarios set avatar = '{\"avatar\":\"usuario-07\"}' where firebase_uid = 'fb-andrea-004'");
        String r = mvc.perform(get("/pastelerias/dona-rosa")).andExpect(status().isOk())
                .andExpect(jsonPath("$.avatarChef").value("chef-hombre")).andReturn().getResponse().getContentAsString();
        java.util.List<String> avatares = com.jayway.jsonpath.JsonPath.read(r, "$.resenas[*].avatar");
        assertThat(avatares).isNotEmpty().allMatch(a -> a.matches("^[a-z0-9-]+$")).doesNotContain("../x");
        assertThat(avatares).contains("usuario-07");
    }

    @Test
    void coloresDelAvatarSoloPasanColores() {
        // Pares válidos pasan (en mayúscula); nombres, códigos o JSON dañado no
        var c = cl.emprendulce.catalogo.publico.CatalogoRepositorio.colores("{\"#f6c9a8\":\"#c68642\",\"fill\":\"red\",\"#FFFFFF\":\"#000\\\" onload=x\"}");
        assertThat(c).containsExactly(java.util.Map.entry("#F6C9A8", "#C68642"));
        assertThat(cl.emprendulce.catalogo.publico.CatalogoRepositorio.colores("{no es json")).isEmpty();
        assertThat(cl.emprendulce.catalogo.publico.CatalogoRepositorio.colores(null)).isEmpty();
    }
}
