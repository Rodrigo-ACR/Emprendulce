package cl.emprendulce.produccion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cl.emprendulce.produccion.merma.MermaCero;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Producción del día y Merma Cero contra PostgreSQL y Redis de verdad.
 * Los datos de prueba (pedidos de días anteriores) los pone una conexión aparte con la cuenta dueña,
 * así el servicio puede correr con su propio usuario (ed_produccion) y se prueban también sus permisos.
 * Al terminar borra todo lo que creó.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prueba")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ProduccionTest {

    static final ZoneId CHILE = ZoneId.of("America/Santiago");
    static final String ROSA = "00000000-0000-0000-0000-0000000000b1";
    static final String TRES_LECHES = "00000000-0000-0000-0000-0000000000c2";   // Pie de limón ($12.990)
    static final String GALLETAS = "00000000-0000-0000-0000-0000000000c3";      // Galletas de avena ($2.900)
    static final String KUCHEN = "00000000-0000-0000-0000-0000000000c5";        // Kuchen de nuez ($13.990)
    static final List<UUID> pedidosCreados = new ArrayList<>();

    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redis;

    /** Conexión con la cuenta dueña, solo para preparar y limpiar datos (el servicio no la usa). */
    static JdbcTemplate dueña() {
        var ds = new DriverManagerDataSource(
                System.getProperty("prueba.admin.url", System.getProperty("spring.datasource.url", "jdbc:postgresql://localhost:5432/ed")),
                System.getProperty("prueba.admin.usuario", "emprendulce"), System.getProperty("prueba.admin.clave", "prueba"));
        return new JdbcTemplate(ds);
    }

    /** Simula el ingreso con la verificación hecha y deja ed:persona:<uid> en Redis, como hace Usuarios. */
    RequestPostProcessor como(String uid) {
        redis.opsForValue().set("ed:2fa:ok:" + uid + ":100", "codigo");
        dueña().queryForList("""
                select json_build_object('id', u.id, 'nombre', u.nombre, 'correo', u.correo, 'rol', u.rol, 'pasteleriaId', p.id)::text
                from usuarios.usuarios u left join catalogo.pastelerias p on p.usuario_id = u.id where u.firebase_uid = ?""", String.class, uid)
          .forEach(p -> redis.opsForValue().set("ed:persona:" + uid, p));
        return jwt().jwt(j -> j.subject(uid).claim("auth_time", 100));
    }
    RequestPostProcessor rosa() { return como("fb-rosa-002"); }

    /** Crea un pedido de Camila a Rosa con una línea, para el día y estado indicados. */
    static void pedido(ZonedDateTime entrega, String estado, String producto, int cantidad) {
        JdbcTemplate d = dueña();
        UUID camila = d.queryForObject("select id from usuarios.usuarios where firebase_uid = 'fb-camila-003'", UUID.class);
        UUID id = d.queryForObject("""
                insert into pedidos.pedidos (clienta_id, pasteleria_id, estado, tipo_entrega, entrega_programada, subtotal, total)
                values (?, ?::uuid, ?::pedidos.estado_pedido, 'retiro', ?, 1000, 1000) returning id""",
                UUID.class, camila, ROSA, estado, entrega.toOffsetDateTime());
        d.update("insert into pedidos.pedido_items (pedido_id, producto_id, nombre, cantidad, precio_unitario) values (?, ?::uuid, 'Prueba', ?, 1000)",
                id, producto, cantidad);
        pedidosCreados.add(id);
    }

    @BeforeAll
    static void preparar() {
        limpiar();
        LocalDate hoy = LocalDate.now(CHILE);
        // Los últimos 4 días iguales a hoy se vendieron 3, 4, 3 y 4 del producto (promedio 3,5 -> se sugiere 4)
        int[] vendidos = {3, 4, 3, 4};
        for (int s = 4; s >= 1; s--) pedido(hoy.minusWeeks(s).atTime(11, 0).atZone(CHILE), "entregado", TRES_LECHES, vendidos[4 - s]);
        // Hoy hay 3 pedidos para las 10:00 y uno cancelado que no cuenta
        pedido(hoy.atTime(10, 0).atZone(CHILE), "aceptado", TRES_LECHES, 3);
        pedido(hoy.atTime(9, 0).atZone(CHILE), "cancelado", TRES_LECHES, 9);
    }

    @AfterAll
    static void limpiar() {
        JdbcTemplate d = dueña();
        for (UUID id : pedidosCreados) {
            d.update("delete from pedidos.pedido_items where pedido_id = ?", id);
            d.update("delete from pedidos.pedido_estados where pedido_id = ?", id);
            d.update("delete from pedidos.pedidos where id = ?", id);
        }
        pedidosCreados.clear();
        d.update("delete from produccion.tandas where pasteleria_id = ?::uuid", ROSA);
        d.update("delete from merma.packs_merma where pasteleria_id = ?::uuid and titulo = 'Pack sorpresa dulce' and creado_en > now() - interval '1 day'", ROSA);
    }

    @Test @Order(1)
    void soloPastelerias() throws Exception {
        mvc.perform(get("/produccion/hoy")).andExpect(status().isUnauthorized());
        mvc.perform(get("/produccion/hoy").with(como("fb-camila-003"))).andExpect(status().isForbidden())
           .andExpect(jsonPath("$.mensaje").value("Esto es solo para pastelerías."));
        mvc.perform(get("/merma/hoy").with(como("fb-camila-003"))).andExpect(status().isForbidden());
    }

    @Test @Order(2)
    void sugiereSegunLosMismosDias() throws Exception {
        mvc.perform(get("/produccion/hoy").with(rosa()))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.items[?(@.productoId == '" + TRES_LECHES + "')].pedidas").value(contains(3)))
           .andExpect(jsonPath("$.items[?(@.productoId == '" + TRES_LECHES + "')].promedio").value(contains(3.5)))
           .andExpect(jsonPath("$.items[?(@.productoId == '" + TRES_LECHES + "')].sugerido").value(contains(4)))
           .andExpect(jsonPath("$.items[?(@.productoId == '" + TRES_LECHES + "')].unidades").value(contains(4)))
           .andExpect(jsonPath("$.items[?(@.productoId == '" + TRES_LECHES + "')].hasta").value(contains("10:00")))
           .andExpect(jsonPath("$.sugerencia.productoId").value(TRES_LECHES))
           .andExpect(jsonPath("$.sugerencia.historial", contains(3, 4, 3, 4)))
           .andExpect(jsonPath("$.sugerencia.texto", containsString("te sugiero hornear 4 de Pie de limón en vez de 3")))
           .andExpect(jsonPath("$.sugerencia.texto", containsString("3,5 en promedio")))
           .andExpect(jsonPath("$.otros[*].productoId", hasItem(KUCHEN)));
    }

    @Test @Order(3)
    void guardarAgregarYQuitar() throws Exception {
        // Ajusta unidades y lo marca listo
        mvc.perform(put("/produccion/hoy/" + TRES_LECHES).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"unidades\":5,\"hecho\":true}"))
           .andExpect(status().isNoContent());
        // Agrega a mano un producto sin pedidos (para la vitrina)
        mvc.perform(put("/produccion/hoy/" + KUCHEN).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"unidades\":2,\"hecho\":false}"))
           .andExpect(status().isNoContent());
        mvc.perform(get("/produccion/hoy").with(rosa()))
           .andExpect(jsonPath("$.listos").value(1))
           .andExpect(jsonPath("$.items[?(@.productoId == '" + TRES_LECHES + "')].unidades").value(contains(5)))
           .andExpect(jsonPath("$.items[?(@.productoId == '" + TRES_LECHES + "')].hecho").value(contains(true)))
           .andExpect(jsonPath("$.items[?(@.productoId == '" + KUCHEN + "')].unidades").value(contains(2)))
           // Lo listo queda al final
           .andExpect(jsonPath("$.items[-1].productoId").value(TRES_LECHES));
        // Reglas: unidades fuera de rango y producto de otra pastelería
        mvc.perform(put("/produccion/hoy/" + KUCHEN).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"unidades\":1000,\"hecho\":false}"))
           .andExpect(status().isBadRequest());
        mvc.perform(put("/produccion/hoy/" + KUCHEN).with(como("fb-lila-005")).contentType(MediaType.APPLICATION_JSON).content("{\"unidades\":1,\"hecho\":false}"))
           .andExpect(status().isNotFound());
        // Quitar el agregado a mano
        mvc.perform(delete("/produccion/hoy/" + KUCHEN).with(rosa())).andExpect(status().isNoContent());
        mvc.perform(get("/produccion/hoy").with(rosa())).andExpect(jsonPath("$.items[?(@.productoId == '" + KUCHEN + "')]").isEmpty());
    }

    @Test @Order(4)
    void todoListo() throws Exception {
        mvc.perform(put("/produccion/hoy/" + KUCHEN).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"unidades\":2,\"hecho\":false}"));
        mvc.perform(post("/produccion/hoy/listo").with(rosa())).andExpect(jsonPath("$.marcados").value(greaterThanOrEqualTo(1)));
        mvc.perform(get("/produccion/hoy").with(rosa())).andExpect(jsonPath("$.items[*].hecho", everyItem(is(true))));
    }

    @Test @Order(5)
    void mermaVistaPrevia() throws Exception {
        // 4 kuchen y 7 galletas en 2 packs: 2 kuchen y 3 galletas por pack; sobra 1 galleta
        String cuerpo = "{\"packs\":2,\"sobras\":[{\"productoId\":\"" + KUCHEN + "\",\"cantidad\":4},{\"productoId\":\"" + GALLETAS + "\",\"cantidad\":7}]}";
        int original = 2 * 13990 + 3 * 2900;
        mvc.perform(post("/merma/vista-previa").with(rosa()).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.porPack[*].cantidad", contains(2, 3)))
           .andExpect(jsonPath("$.precioOriginal").value(original))
           .andExpect(jsonPath("$.precioSugerido").value(MermaCero.precioSugerido(original)))
           .andExpect(jsonPath("$.fueraDelReparto", contains("1 Galletas de avena")))
           .andExpect(jsonPath("$.descripcion").value("2 Kuchen de nuez, 3 Galletas de avena por pack"))
           .andExpect(jsonPath("$.kgPorPack").value(0.75));
        // No alcanza para tantos packs
        mvc.perform(post("/merma/vista-previa").with(rosa()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"packs\":5,\"sobras\":[{\"productoId\":\"" + KUCHEN + "\",\"cantidad\":4}]}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje", containsString("no alcanza")));
    }

    @Test @Order(6)
    void publicarYRetirar() throws Exception {
        String base = "\"packs\":2,\"sobras\":[{\"productoId\":\"" + KUCHEN + "\",\"cantidad\":4},{\"productoId\":\"" + GALLETAS + "\",\"cantidad\":6}]";
        int original = 2 * 13990 + 3 * 2900;
        // Precio sin descuento suficiente y hora de retiro ya pasada: no se publica
        mvc.perform(post("/merma/packs").with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{" + base + ",\"precio\":" + (original - 100) + "}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje", containsString("20 %")));
        mvc.perform(post("/merma/packs").with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{" + base + ",\"retiroHasta\":\"25:00\"}"))
           .andExpect(status().isBadRequest());
        // Con el precio sugerido
        String r = mvc.perform(post("/merma/packs").with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{" + base + ",\"retiroHasta\":\"23:59\"}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.precio").value(MermaCero.precioSugerido(original)))
           .andExpect(jsonPath("$.cantidad").value(2)).andExpect(jsonPath("$.disponibles").value(2))
           .andExpect(jsonPath("$.vigente").value(true))
           .andReturn().getResponse().getContentAsString();
        String id = r.replaceAll(".*\"id\":\"([^\"]+)\".*", "$1");
        mvc.perform(get("/merma/hoy").with(rosa()))
           .andExpect(jsonPath("$.packs[0].id").value(id))
           .andExpect(jsonPath("$.productos[*].productoId", hasItem(KUCHEN)));
        // Otra pastelería no puede retirarlo; Rosa sí, una vez
        mvc.perform(delete("/merma/packs/" + id).with(como("fb-lila-005"))).andExpect(status().isNotFound());
        mvc.perform(delete("/merma/packs/" + id).with(rosa())).andExpect(status().isNoContent());
        mvc.perform(delete("/merma/packs/" + id).with(rosa())).andExpect(status().isNotFound());
        mvc.perform(get("/merma/hoy").with(rosa())).andExpect(jsonPath("$.packs[0].vigente").value(false));
    }

    @Test
    void precioSugeridoTerminaEn90() {
        assertThat(MermaCero.precioSugerido(8050)).isEqualTo(3190);
        assertThat(MermaCero.precioSugerido(36680)).isEqualTo(14590);
        assertThat(MermaCero.precioSugerido(900)).isEqualTo(450);
        assertThat(MermaCero.precioSugerido(2)).isEqualTo(1);
    }
}
