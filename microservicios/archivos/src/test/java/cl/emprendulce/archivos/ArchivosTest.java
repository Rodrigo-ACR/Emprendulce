package cl.emprendulce.archivos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Comparator;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Subida, revisión, entrega y borrado de fotos, contra PostgreSQL y Redis de verdad y una carpeta temporal. */
@SpringBootTest(properties = "emprendulce.carpeta=target/archivos-prueba")
@AutoConfigureMockMvc
@ActiveProfiles("prueba")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ArchivosTest {

    static final String TORTA = "00000000-0000-0000-0000-0000000000c1";     // producto de Doña Rosa
    static final Path CARPETA = Paths.get("target/archivos-prueba");

    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate db;

    static String primera;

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
    RequestPostProcessor rosa() { return como("fb-rosa-002"); }

    /** Arma la subida de una foto de prueba (PUT multipart). */
    static MockMultipartHttpServletRequestBuilder subir(String ruta, String archivo) throws Exception {
        byte[] bytes = new ClassPathResourceBytes(archivo).leer();
        var b = multipart(ruta).file(new MockMultipartFile("foto", archivo, "image/webp", bytes));
        b.with(r -> { r.setMethod("PUT"); return r; });
        return b;
    }

    /** Lee un archivo de src/test/resources/fotos. */
    record ClassPathResourceBytes(String nombre) {
        byte[] leer() throws Exception { return ArchivosTest.class.getResourceAsStream("/fotos/" + nombre).readAllBytes(); }
    }

    @AfterAll
    static void limpiar(@Autowired JdbcTemplate d) throws Exception {
        d.update("update emprendulce.productos set foto = null where id = ?::uuid", TORTA);
        d.update("update emprendulce.pastelerias set foto_chef = null where slug = 'dona-rosa'");
        if (Files.exists(CARPETA)) try (var s = Files.walk(CARPETA)) { s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        d.update("delete from emprendulce.sitio_ajustes");   // banners y portada de prueba (viven en la base, archivo 28)
    }

    @Test @Order(1)
    void subirFotoLeQuitaLosDatosDeLaCamara() throws Exception {
        var r = mvc.perform(subir("/archivos/panel/productos/" + TORTA, "con-exif.webp").with(rosa()))
                   .andExpect(status().isOk()).andReturn();
        primera = JsonPath.read(r.getResponse().getContentAsString(), "$.foto");
        assertThat(primera).matches("/api/archivos/productos/00000000-0000-0000-0000-0000000000b1/[0-9a-f-]{36}\\.webp");
        // Quedó anotada en la base
        assertThat(db.queryForObject("select foto from emprendulce.productos where id = ?::uuid", String.class, TORTA)).isEqualTo(primera);
        // El archivo guardado ya no trae EXIF ni XMP, pero sigue siendo un .webp
        Path guardado = CARPETA.resolve(primera.substring("/api/archivos/".length()));
        String contenido = new String(Files.readAllBytes(guardado), StandardCharsets.ISO_8859_1);
        assertThat(contenido).startsWith("RIFF").contains("WEBP").doesNotContain("CelularSecreto").doesNotContain("GPS secreto");
        // Y se puede ver sin sesión, como imagen y con nosniff
        mvc.perform(get(primera.substring("/api".length())))
           .andExpect(status().isOk())
           .andExpect(header().string("Content-Type", "image/webp"))
           .andExpect(header().string("X-Content-Type-Options", "nosniff"))
           .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("immutable")));
    }

    @Test @Order(2)
    void cambiarLaFotoBorraLaAnterior() throws Exception {
        var r = mvc.perform(subir("/archivos/panel/productos/" + TORTA, "limpia.webp").with(rosa())).andExpect(status().isOk()).andReturn();
        String segunda = JsonPath.read(r.getResponse().getContentAsString(), "$.foto");
        assertThat(segunda).isNotEqualTo(primera);
        assertThat(Files.exists(CARPETA.resolve(primera.substring("/api/archivos/".length())))).isFalse();
        mvc.perform(get(primera.substring("/api".length()))).andExpect(status().isNotFound());
        // Quitarla deja el producto sin foto y borra el archivo
        mvc.perform(delete("/archivos/panel/productos/" + TORTA).with(rosa())).andExpect(status().isNoContent());
        assertThat(db.queryForObject("select foto from emprendulce.productos where id = ?::uuid", String.class, TORTA)).isNull();
        assertThat(Files.exists(CARPETA.resolve(segunda.substring("/api/archivos/".length())))).isFalse();
    }

    @Test @Order(3)
    void fotosQueNoSirven() throws Exception {
        String ruta = "/archivos/panel/productos/" + TORTA;
        mvc.perform(subir(ruta, "foto.png").with(rosa())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("La foto debe ser .webp."));
        mvc.perform(subir(ruta, "chica.webp").with(rosa())).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("La foto es muy chica: debe medir al menos 200 x 200 píxeles."));
        mvc.perform(subir(ruta, "animada.webp").with(rosa())).andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("La foto no puede ser animada."));
        mvc.perform(subir(ruta, "falsa.webp").with(rosa())).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("La foto está dañada o no es una imagen."));
        assertThat(db.queryForObject("select foto from emprendulce.productos where id = ?::uuid", String.class, TORTA)).isNull();
    }

    @Test @Order(4)
    void soloLaDuenaPuedeCambiarSuProducto() throws Exception {
        String ruta = "/archivos/panel/productos/" + TORTA;
        mvc.perform(subir(ruta, "limpia.webp")).andExpect(status().isUnauthorized());
        mvc.perform(subir(ruta, "limpia.webp").with(como("fb-camila-003"))).andExpect(status().isForbidden());
        mvc.perform(subir(ruta, "limpia.webp").with(como("fb-lila-005"))).andExpect(status().isNotFound());
        mvc.perform(delete(ruta).with(como("fb-lila-005"))).andExpect(status().isNotFound());
    }

    @Test @Order(5)
    void nombresRarosNoEntreganNada() throws Exception {
        mvc.perform(get("/archivos/productos/00000000-0000-0000-0000-0000000000b1/..%2F..%2Fapplication.yml")).andExpect(status().is4xxClientError());
        mvc.perform(get("/archivos/productos/00000000-0000-0000-0000-0000000000b1/foto.png")).andExpect(status().isNotFound());
        mvc.perform(get("/archivos/otra/00000000-0000-0000-0000-0000000000b1/" + java.util.UUID.randomUUID() + ".webp")).andExpect(status().is4xxClientError());
    }

    @Test @Order(6)
    void fotoDeLaChef() throws Exception {
        mvc.perform(subir("/archivos/panel/pastelerias/chef", "limpia.webp").with(rosa())).andExpect(status().isOk());
        assertThat(db.queryForObject("select foto_chef from emprendulce.pastelerias where slug = 'dona-rosa'", String.class))
            .startsWith("/api/archivos/pastelerias/00000000-0000-0000-0000-0000000000b1/");
        mvc.perform(subir("/archivos/panel/pastelerias/portada", "limpia.webp").with(rosa())).andExpect(status().isBadRequest());
        mvc.perform(delete("/archivos/panel/pastelerias/chef").with(rosa())).andExpect(status().isNoContent());
        assertThat(db.queryForObject("select foto_chef from emprendulce.pastelerias where slug = 'dona-rosa'", String.class)).isNull();
    }

    // ---------- Postulaciones: archivos privados ----------

    /** Un PDF mínimo de verdad (con su marca de inicio y de fin). */
    static byte[] pdf(String contenido) {
        return ("%PDF-1.4\n1 0 obj << /Type /Catalog >> endobj\n" + contenido + "\ntrailer << /Root 1 0 R >>\n%%EOF\n").getBytes(StandardCharsets.ISO_8859_1);
    }

    static MockMultipartHttpServletRequestBuilder subirArchivo(String tipo, byte[] bytes) {
        var b = multipart("/archivos/postulacion/" + tipo).file(new MockMultipartFile("archivo", "x", "application/octet-stream", bytes));
        b.with(r -> { r.setMethod("PUT"); return r; });
        return b;
    }

    @Test @Order(7)
    void archivosDeLaPostulacionSonPrivados() throws Exception {
        var andrea = como("fb-andrea-004");
        // Una foto de producto y la resolución en PDF
        var r = mvc.perform(subirArchivo("producto", new ClassPathResourceBytes("con-exif.webp").leer()).with(andrea)).andExpect(status().isOk()).andReturn();
        String foto = JsonPath.read(r.getResponse().getContentAsString(), "$.ruta");
        assertThat(foto).matches("/api/archivos/postulaciones/00000000-0000-0000-0000-000000000004/[0-9a-f-]{36}\\.webp");
        r = mvc.perform(subirArchivo("resolucion", pdf("% resolucion sanitaria")).with(andrea)).andExpect(status().isOk()).andReturn();
        String doc = JsonPath.read(r.getResponse().getContentAsString(), "$.ruta");
        assertThat(doc).endsWith(".pdf");

        String verFoto = foto.replace("/api/archivos/postulaciones/", "/archivos/admin/postulaciones/");
        String verDoc = doc.replace("/api/archivos/postulaciones/", "/archivos/admin/postulaciones/");
        // Nadie sin sesión, ni la misma postulante, ni una pastelería los ve; el admin sí
        mvc.perform(get(verFoto)).andExpect(status().isUnauthorized());
        mvc.perform(get(verFoto).with(andrea)).andExpect(status().isNotFound());
        mvc.perform(get(verFoto).with(rosa())).andExpect(status().isNotFound());
        mvc.perform(get(verDoc).with(como("fb-admin-001")))
           .andExpect(status().isOk()).andExpect(header().string("Content-Type", "application/pdf"))
           .andExpect(header().string("Content-Security-Policy", org.hamcrest.Matchers.startsWith("sandbox")))
           .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        // Tampoco aparecen por la ruta pública de fotos
        mvc.perform(get("/archivos/postulaciones/00000000-0000-0000-0000-000000000004/x.webp")).andExpect(status().is4xxClientError());
    }

    @Test @Order(8)
    void documentosQueNoSirven() throws Exception {
        var andrea = como("fb-andrea-004");
        mvc.perform(subirArchivo("producto", pdf("% un pdf"))).andExpect(status().isUnauthorized());
        mvc.perform(subirArchivo("producto", pdf("% un pdf")).with(andrea)).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("Aquí va una foto, no un PDF."));
        mvc.perform(subirArchivo("resolucion", pdf("<< /S /JavaScript /JS (app.alert(1)) >>")).with(andrea)).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value(org.hamcrest.Matchers.startsWith("Ese PDF trae contenido que no aceptamos")));
        mvc.perform(subirArchivo("resolucion", "%PDF-1.4 sin final".getBytes()).with(andrea)).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("El PDF está incompleto o dañado."));
        mvc.perform(subirArchivo("otra-cosa", pdf("x")).with(andrea)).andExpect(status().isBadRequest());
    }

    // ---------- Imagen del banner de la portada (la elige el admin) ----------

    @Test @Order(20)
    void soloElAdminCambiaElBanner() throws Exception {
        // Sin imagen elegida: la web muestra el dibujo
        mvc.perform(get("/archivos/sitio/portada")).andExpect(status().isOk()).andExpect(jsonPath("$.foto").doesNotExist());
        // Sin sesión no entra; una pastelería o una clienta ven "no existe"
        mvc.perform(subir("/archivos/admin/portada", "banner.webp")).andExpect(status().isUnauthorized());
        mvc.perform(subir("/archivos/admin/portada", "banner.webp").with(rosa())).andExpect(status().isNotFound());
        mvc.perform(subir("/archivos/admin/portada", "banner.webp").with(como("fb-camila-003"))).andExpect(status().isNotFound());
        mvc.perform(delete("/archivos/admin/portada").with(rosa())).andExpect(status().isNotFound());
    }

    @Test @Order(21)
    void elBannerDebeSerHorizontalYGrande() throws Exception {
        var admin = como("fb-admin-001");
        mvc.perform(subir("/archivos/admin/portada", "limpia.webp").with(admin)).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("Para el banner la imagen debe medir al menos 1000 x 400 píxeles."));
        mvc.perform(subir("/archivos/admin/portada", "vertical.webp").with(admin)).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("Para el banner usa una imagen horizontal (más ancha que alta)."));
        mvc.perform(subir("/archivos/admin/portada", "foto.png").with(admin)).andExpect(status().isBadRequest());
    }

    @Test @Order(22)
    void cambiarVerYQuitarElBanner() throws Exception {
        var admin = como("fb-admin-001");
        // Sube una y queda como la actual
        var r1 = mvc.perform(subir("/archivos/admin/portada", "banner.webp").with(admin)).andExpect(status().isOk()).andReturn();
        String primera = com.jayway.jsonpath.JsonPath.read(r1.getResponse().getContentAsString(), "$.foto");
        assertThat(primera).matches("/api/archivos/sitio/portada/[0-9a-f-]{36}\\.webp");
        mvc.perform(get("/archivos/sitio/portada")).andExpect(jsonPath("$.foto").value(primera));
        String ruta1 = primera.replace("/api", "");
        mvc.perform(get(ruta1)).andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/webp"))
           .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        // Sube otra: cambia el nombre (no hay caché vieja) y la anterior se borra
        var r2 = mvc.perform(subir("/archivos/admin/portada", "banner.webp").with(admin)).andExpect(status().isOk()).andReturn();
        String segunda = com.jayway.jsonpath.JsonPath.read(r2.getResponse().getContentAsString(), "$.foto");
        assertThat(segunda).isNotEqualTo(primera);
        mvc.perform(get(ruta1)).andExpect(status().isNotFound());
        // Nombres raros no salen de la carpeta
        mvc.perform(get("/archivos/sitio/portada/actual")).andExpect(status().isNotFound());
        mvc.perform(get("/archivos/sitio/portada/..%2F..%2Fsecreto.webp")).andExpect(status().is4xxClientError());
        // La quita: vuelve el dibujo y el archivo ya no está
        mvc.perform(delete("/archivos/admin/portada").with(admin)).andExpect(status().isNoContent());
        mvc.perform(get("/archivos/sitio/portada")).andExpect(jsonPath("$.foto").doesNotExist());
        mvc.perform(get(segunda.replace("/api", ""))).andExpect(status().isNotFound());
    }

    @Test @Order(23)
    void ajustarLaImagenDelBanner() throws Exception {
        var admin = como("fb-admin-001");
        String centrado = "{\"x\":50,\"y\":50,\"zoom\":100}";
        // Sin imagen no hay nada que ajustar
        mvc.perform(put("/archivos/admin/portada/ajuste").with(admin).contentType("application/json").content(centrado))
           .andExpect(status().isConflict());
        mvc.perform(subir("/archivos/admin/portada", "banner.webp").with(admin)).andExpect(status().isOk());
        // Parte centrada
        mvc.perform(get("/archivos/sitio/portada")).andExpect(jsonPath("$.ajuste.x").value(50)).andExpect(jsonPath("$.ajuste.zoom").value(100));
        // Solo el admin ajusta
        mvc.perform(put("/archivos/admin/portada/ajuste").with(rosa()).contentType("application/json").content(centrado))
           .andExpect(status().isNotFound());
        mvc.perform(put("/archivos/admin/portada/ajuste").contentType("application/json").content(centrado))
           .andExpect(status().isUnauthorized());
        // Valores fuera de rango se rechazan
        for (String malo : new String[] {"{\"x\":-1,\"y\":50,\"zoom\":100}", "{\"x\":50,\"y\":101,\"zoom\":100}",
                                         "{\"x\":50,\"y\":50,\"zoom\":99}", "{\"x\":50,\"y\":50,\"zoom\":201}"}) {
            mvc.perform(put("/archivos/admin/portada/ajuste").with(admin).contentType("application/json").content(malo))
               .andExpect(status().isBadRequest());
        }
        // Guarda un ajuste y se ve en la portada
        mvc.perform(put("/archivos/admin/portada/ajuste").with(admin).contentType("application/json").content("{\"x\":80,\"y\":30,\"zoom\":150}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.zoom").value(150));
        mvc.perform(get("/archivos/sitio/portada")).andExpect(jsonPath("$.ajuste.x").value(80))
           .andExpect(jsonPath("$.ajuste.y").value(30)).andExpect(jsonPath("$.ajuste.zoom").value(150));
        // Imagen nueva: el ajuste vuelve a centrado
        mvc.perform(subir("/archivos/admin/portada", "banner.webp").with(admin)).andExpect(status().isOk());
        mvc.perform(get("/archivos/sitio/portada")).andExpect(jsonPath("$.ajuste.x").value(50)).andExpect(jsonPath("$.ajuste.zoom").value(100));
        // Deja todo limpio
        mvc.perform(delete("/archivos/admin/portada").with(admin)).andExpect(status().isNoContent());
    }

    // ---------- Galería: hasta 5 fotos por producto (la principal y 4 más) ----------

    /** Sube una foto a la galería (POST con archivo). */
    static MockMultipartHttpServletRequestBuilder agregar(String archivo) throws Exception {
        return multipart("/archivos/panel/productos/" + TORTA + "/fotos")
                .file(new MockMultipartFile("foto", archivo, "image/webp", new ClassPathResourceBytes(archivo).leer()));
    }

    @Test @Order(30)
    void galeriaHastaCincoFotos() throws Exception {
        String g = "/archivos/panel/productos/" + TORTA + "/fotos";
        // Parte sin foto principal: la primera que se agrega queda como principal
        mvc.perform(delete("/archivos/panel/productos/" + TORTA).with(rosa()));
        db.update("delete from emprendulce.producto_fotos where producto_id = ?::uuid", TORTA);
        mvc.perform(agregar("limpia.webp").with(rosa())).andExpect(status().isOk())
           .andExpect(jsonPath("$.principal").value(org.hamcrest.Matchers.startsWith("/api/archivos/productos/")))
           .andExpect(jsonPath("$.fotos.length()").value(0));
        // Las siguientes 4 van a la galería, en orden
        for (int i = 1; i <= 4; i++) {
            mvc.perform(agregar("limpia.webp").with(rosa())).andExpect(status().isOk())
               .andExpect(jsonPath("$.fotos.length()").value(i)).andExpect(jsonPath("$.fotos[" + (i - 1) + "].orden").value(i));
        }
        // La sexta no: máximo 5 en total
        mvc.perform(agregar("limpia.webp").with(rosa())).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.mensaje").value("Cada producto puede tener hasta 5 fotos (la principal y 4 más)."));
        // Las fotos que no sirven se rechazan igual que la principal
        mvc.perform(delete("/archivos/panel/productos/" + TORTA + "/fotos/" + idFoto(0)).with(rosa())).andExpect(status().isOk());
        mvc.perform(agregar("animada.webp").with(rosa())).andExpect(status().isBadRequest());
        mvc.perform(agregar("foto.png").with(rosa())).andExpect(status().isBadRequest());
        // Ver la galería
        mvc.perform(get(g).with(rosa())).andExpect(status().isOk()).andExpect(jsonPath("$.fotos.length()").value(3))
           .andExpect(jsonPath("$.fotos[*].orden").value(org.hamcrest.Matchers.contains(1, 2, 3)));   // sin huecos después de borrar
    }

    @Test @Order(31)
    void ordenarYHacerPrincipal() throws Exception {
        String g = "/archivos/panel/productos/" + TORTA + "/fotos";
        String a = idFoto(0), b = idFoto(1), c = idFoto(2);
        String principalAntes = db.queryForObject("select foto from emprendulce.productos where id = ?::uuid", String.class, TORTA);
        String fotoDeC = db.queryForObject("select foto from emprendulce.producto_fotos where id = ?::uuid", String.class, c);
        // Ordenar: hay que mandar todas
        mvc.perform(put(g + "/orden").with(rosa()).contentType("application/json").content("{\"ids\":[\"" + c + "\",\"" + a + "\",\"" + b + "\"]}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.fotos[0].id").value(c));
        mvc.perform(put(g + "/orden").with(rosa()).contentType("application/json").content("{\"ids\":[\"" + c + "\",\"" + a + "\"]}"))
           .andExpect(status().isBadRequest());
        mvc.perform(put(g + "/orden").with(rosa()).contentType("application/json").content("{\"ids\":[\"" + c + "\",\"" + c + "\",\"" + a + "\"]}"))
           .andExpect(status().isBadRequest());
        // Hacer principal la c: la principal de antes toma su lugar (no se pierde ninguna)
        mvc.perform(post(g + "/" + c + "/principal").with(rosa())).andExpect(status().isOk())
           .andExpect(jsonPath("$.principal").value(fotoDeC))
           .andExpect(jsonPath("$.fotos[0].foto").value(principalAntes))
           .andExpect(jsonPath("$.fotos.length()").value(3));
        // Quitar la principal: la primera de la galería sube a principal
        mvc.perform(delete("/archivos/panel/productos/" + TORTA).with(rosa())).andExpect(status().isNoContent());
        mvc.perform(get(g).with(rosa())).andExpect(jsonPath("$.principal").value(principalAntes)).andExpect(jsonPath("$.fotos.length()").value(2));
    }

    @Test @Order(32)
    void otraPasteleriaNoTocaLaGaleria() throws Exception {
        String g = "/archivos/panel/productos/" + TORTA + "/fotos";
        var lila = como("fb-lila-005");   // dueña de Lila Vegana, no de Doña Rosa
        mvc.perform(get(g).with(lila)).andExpect(status().isNotFound());
        mvc.perform(agregar("limpia.webp").with(lila)).andExpect(status().isNotFound());
        mvc.perform(delete(g + "/" + idFoto(0)).with(lila)).andExpect(status().isNotFound());
        mvc.perform(post(g + "/" + idFoto(0) + "/principal").with(lila)).andExpect(status().isNotFound());
        mvc.perform(get(g).with(como("fb-camila-003"))).andExpect(status().isForbidden());   // una clienta
        mvc.perform(get(g)).andExpect(status().isUnauthorized());
        // Una foto de otro producto no se puede usar con este
        mvc.perform(delete("/archivos/panel/productos/00000000-0000-0000-0000-0000000000c4/fotos/" + idFoto(0)).with(rosa()))
           .andExpect(status().isNotFound());
        // Deja el producto limpio
        db.update("delete from emprendulce.producto_fotos where producto_id = ?::uuid", TORTA);
    }

    /** El id de la foto de más que está en esa posición (0 = la primera). */
    String idFoto(int posicion) {
        return db.queryForList("select id::text from emprendulce.producto_fotos where producto_id = ?::uuid order by orden", String.class, TORTA)
                .get(posicion);
    }

    // ---------- Banners de la portada ----------

    String json(String ruta, RequestPostProcessor quien, String metodo, String cuerpo, int estado) throws Exception {
        var b = switch (metodo) {
            case "POST" -> post(ruta); case "PUT" -> put(ruta); case "DELETE" -> delete(ruta); default -> get(ruta);
        };
        if (cuerpo != null) b = b.contentType("application/json").content(cuerpo);
        return mvc.perform(b.with(quien)).andExpect(status().is(estado)).andReturn().getResponse().getContentAsString();
    }

    @Test @Order(40)
    void bannersDePartidaYSoloAdmin() throws Exception {
        // Parte con el principal activo y el del momento apagado; en la portada solo sale el principal
        mvc.perform(get("/archivos/sitio/banners")).andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].tipo").value("principal"));
        var admin = como("fb-admin-001");
        mvc.perform(get("/archivos/admin/banners").with(admin)).andExpect(jsonPath("$[1].tipo").value("momento"))
           .andExpect(jsonPath("$[1].activo").value(false));
        // Nadie más
        json("/archivos/admin/banners", rosa(), "GET", null, 404);
        json("/archivos/admin/banners", rosa(), "POST", "{\"titulo\":\"Hola\"}", 404);
        mvc.perform(get("/archivos/admin/banners")).andExpect(status().isUnauthorized());
    }

    @Test @Order(41)
    void crearBannerPropioConValidaciones() throws Exception {
        var admin = como("fb-admin-001");
        // Enlaces externos o raros no: solo páginas de Emprendulce
        for (String malo : new String[] {"https://otra.cl", "//otra.cl", "javascript:alert(1)", "/buscar<script>"}) {
            json("/archivos/admin/banners", admin, "POST", "{\"titulo\":\"Navidad\",\"boton\":\"Ver\",\"enlace\":\"" + malo + "\"}", 400);
        }
        json("/archivos/admin/banners", admin, "POST", "{\"titulo\":\"<b>x</b>\"}", 400);
        json("/archivos/admin/banners", admin, "POST", "{\"texto\":\"sin título\"}", 400);
        json("/archivos/admin/banners", admin, "POST", "{\"titulo\":\"Navidad\",\"boton\":\"Ver\"}", 400);   // botón sin enlace
        json("/archivos/admin/banners", admin, "POST", "{\"titulo\":\"Navidad\",\"posicion\":\"arriba\"}", 400);
        // Uno bueno: queda apagado
        String r = json("/archivos/admin/banners", admin, "POST",
                "{\"titulo\":\"Tortas de Navidad\",\"texto\":\"Pide la tuya antes del 24\",\"boton\":\"Ver tortas\",\"enlace\":\"/buscar?categoria=tortas\",\"posicion\":\"derecha\"}", 201);
        String id = com.jayway.jsonpath.JsonPath.read(r, "$.id");
        assertThat((Boolean) com.jayway.jsonpath.JsonPath.read(r, "$.activo")).isFalse();
        // Sin imagen no se puede activar
        json("/archivos/admin/banners/" + id, admin, "PUT", "{\"activo\":true}", 400);
        // Con imagen sí; una imagen vertical o chica no sirve
        mvc.perform(subir("/archivos/admin/banners/" + id + "/foto", "vertical.webp").with(admin)).andExpect(status().isBadRequest());
        mvc.perform(subir("/archivos/admin/banners/" + id + "/foto", "limpia.webp").with(admin)).andExpect(status().isBadRequest());
        String conFoto = mvc.perform(subir("/archivos/admin/banners/" + id + "/foto", "banner.webp").with(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String foto = com.jayway.jsonpath.JsonPath.read(conFoto, "$.foto");
        assertThat(foto).matches("/api/archivos/sitio/banners/[0-9a-f-]{36}\\.webp");
        mvc.perform(get(foto.replace("/api", ""))).andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/webp"));
        json("/archivos/admin/banners/" + id, admin, "PUT", "{\"activo\":true,\"ajuste\":{\"x\":30,\"y\":60,\"zoom\":120}}", 200);
        // Ahora sale en la portada, después del principal
        mvc.perform(get("/archivos/sitio/banners")).andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[1].titulo").value("Tortas de Navidad")).andExpect(jsonPath("$[1].posicion").value("derecha"))
           .andExpect(jsonPath("$[1].ajuste.zoom").value(120));
    }

    @Test @Order(42)
    void ordenarApagarYBorrar() throws Exception {
        var admin = como("fb-admin-001");
        String todos = json("/archivos/admin/banners", admin, "GET", null, 200);
        java.util.List<String> ids = com.jayway.jsonpath.JsonPath.read(todos, "$[*].id");
        String propio = ids.get(2);
        // El del momento se activa y el propio pasa primero
        json("/archivos/admin/banners/momento", admin, "PUT", "{\"activo\":true}", 200);
        json("/archivos/admin/banners/orden", admin, "PUT", "{\"ids\":[\"" + propio + "\",\"momento\",\"principal\"]}", 200);
        json("/archivos/admin/banners/orden", admin, "PUT", "{\"ids\":[\"momento\",\"principal\"]}", 400);   // faltan
        mvc.perform(get("/archivos/sitio/banners")).andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains(propio, "momento", "principal")));
        // El principal y el del momento no se borran (se apagan)
        json("/archivos/admin/banners/principal", admin, "DELETE", null, 400);
        // No puede quedar ninguno activo
        json("/archivos/admin/banners/principal", admin, "PUT", "{\"activo\":false}", 200);
        json("/archivos/admin/banners/momento", admin, "PUT", "{\"activo\":false}", 200);
        json("/archivos/admin/banners/" + propio, admin, "PUT", "{\"activo\":false}", 400);
        // Borrar el propio (su imagen también) deja la portada como al principio
        json("/archivos/admin/banners/principal", admin, "PUT", "{\"activo\":true}", 200);
        String foto = com.jayway.jsonpath.JsonPath.read(json("/archivos/admin/banners", admin, "GET", null, 200), "$[0].foto");
        json("/archivos/admin/banners/" + propio, admin, "DELETE", null, 204);
        mvc.perform(get(foto.replace("/api", ""))).andExpect(status().isNotFound());
        mvc.perform(get("/archivos/sitio/banners")).andExpect(jsonPath("$[*].id").value(org.hamcrest.Matchers.contains("principal")));
    }

    @Test @Order(99)
    void losAjustesAntiguosDelDiscoPasanALaBase(@Autowired cl.emprendulce.archivos.sitio.AjustesSitio ajustes) throws Exception {
        // Un "actual" antiguo en el disco (texto simple) y nada en la base
        db.update("delete from emprendulce.sitio_ajustes where clave = 'portada.actual'");
        Path viejo = CARPETA.resolve("sitio/portada/actual");
        Files.createDirectories(viejo.getParent());
        Files.writeString(viejo, "11111111-2222-3333-4444-555555555555.webp\n");
        // Se lee del disco una vez y queda copiado en la base
        assertThat(ajustes.leerTexto("portada.actual")).isEqualTo("11111111-2222-3333-4444-555555555555.webp");
        assertThat(db.queryForObject("select valor #>> '{}' from emprendulce.sitio_ajustes where clave = 'portada.actual'", String.class))
                .isEqualTo("11111111-2222-3333-4444-555555555555.webp");
        // Quitar guarda null: el archivo antiguo ya no vuelve
        ajustes.quitar("portada.actual", null);
        assertThat(ajustes.leerTexto("portada.actual")).isNull();
        db.update("delete from emprendulce.sitio_ajustes");
    }
}
