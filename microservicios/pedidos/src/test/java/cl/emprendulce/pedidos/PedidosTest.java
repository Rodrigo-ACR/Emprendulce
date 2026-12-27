package cl.emprendulce.pedidos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cl.emprendulce.pedidos.pagos.Pagos;
import cl.emprendulce.pedidos.pagos.Webpay;
import cl.emprendulce.pedidos.tareas.Conciliacion;
import cl.emprendulce.pedidos.tareas.Vencimientos;
import com.jayway.jsonpath.JsonPath;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Flujo completo de pedidos y pagos (modo simulado) contra PostgreSQL y Redis de verdad. */
@SpringBootTest(properties = "emprendulce.webpay.modo=simulado")
@AutoConfigureMockMvc
@ActiveProfiles("prueba")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PedidosTest {

    @Autowired MockMvc mvc;
    @Autowired StringRedisTemplate redis;
    @Autowired JdbcTemplate db;
    @Autowired Vencimientos vencimientos;
    @MockitoBean KafkaTemplate<String, String> kafka;
    @MockitoSpyBean Webpay webpay;
    @Autowired Pagos pagos;
    @Autowired Conciliacion conciliacion;

    static String codigo, token;

    RequestPostProcessor como(String uid) {
        redis.opsForValue().set("ed:2fa:ok:" + uid + ":100", "codigo");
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
    RequestPostProcessor camila() { return como("fb-camila-003"); }
    RequestPostProcessor rosa() { return como("fb-rosa-002"); }

    static String pedido(String items, String tipo, String extra, int horas) {
        return """
            {"items":[%s],"tipoEntrega":"%s",%s"entrega":"%s","nota":"prueba automatica","alergia":"Frutos <b>secos</b>"}"""
            .formatted(items, tipo, extra, diaQueAtiende(OffsetDateTime.now().plusHours(horas)));
    }
    static final String ITEMS = "{\"tamanoId\":\"00000000-0000-0000-0000-0000000000e1\",\"cantidad\":1,\"textoTorta\":\"Feliz cumple \\\"Tomi\\\"\"},"
            + "{\"tamanoId\":\"00000000-0000-0000-0000-0000000000e4\",\"cantidad\":2}";

    @AfterAll
    static void limpiar(@Autowired JdbcTemplate d) {
        String ids = "(select id from pedidos.pedidos where nota = 'prueba automatica')";
        d.update("delete from catalogo.resenas where pedido_id in " + ids);   // la opinión de prueba
        d.update("delete from pedidos.pagos where pedido_id in " + ids);
        d.update("delete from pedidos.pedido_estados where pedido_id in " + ids);
        d.update("delete from pedidos.pedido_items where pedido_id in " + ids);
        d.update("delete from pedidos.pedidos where nota = 'prueba automatica'");
        // Direcciones de prueba (van cifradas, así que se buscan por dueña, fecha y que ningún pedido las use)
        d.update("""
                delete from usuarios.direcciones dd where dd.creado_en > now() - interval '1 day'
                and dd.usuario_id = (select id from usuarios.usuarios where firebase_uid = 'fb-camila-003')
                and not exists (select 1 from pedidos.pedidos pe where pe.direccion_id = dd.id)""");
    }

    @Test @Order(1)
    void crearPedidoConPreciosDeLaBase() throws Exception {
        var r = mvc.perform(post("/pedidos").with(camila()).contentType(MediaType.APPLICATION_JSON)
                .content(pedido(ITEMS, "despacho", "\"direccionId\":\"00000000-0000-0000-0000-0000000000d1\",", 72)))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.total").value(19990 + 2 * 2900 + 2990))   // precios guardados + despacho de Doña Rosa
           .andReturn();
        codigo = JsonPath.read(r.getResponse().getContentAsString(), "$.codigo");
        assertThat(db.queryForObject("select alergia_avisada from pedidos.pedidos where codigo = ?", String.class, codigo)).isEqualTo("Frutos secos");
        assertThat(db.queryForObject("select personalizacion->>'texto' from pedidos.pedido_items where pedido_id = (select id from pedidos.pedidos where codigo = ?) and cantidad = 1", String.class, codigo))
            .isEqualTo("Feliz cumple \"Tomi\"");
        // Un pedido sin pagar no aparece en "mis pedidos" ni en el tablero de la pastelería
        mvc.perform(get("/pedidos/mios").with(camila())).andExpect(jsonPath("$[?(@.codigo=='" + codigo + "')]", hasSize(0)));
    }

    @Test @Order(2)
    void reglasDelPedido() throws Exception {
        var c = camila();
        String dosPastelerias = "{\"tamanoId\":\"00000000-0000-0000-0000-0000000000e1\",\"cantidad\":1},{\"tamanoId\":\"" +
                db.queryForObject("select id from catalogo.tamanos_producto where producto_id = '00000000-0000-0000-0000-0000000000d1'", String.class) + "\",\"cantidad\":1}";
        mvc.perform(post("/pedidos").with(c).contentType(MediaType.APPLICATION_JSON).content(pedido(dosPastelerias, "retiro", "", 72)))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("Cada pedido es de una sola pastelería."));
        mvc.perform(post("/pedidos").with(c).contentType(MediaType.APPLICATION_JSON).content(pedido("{\"tamanoId\":\"00000000-0000-0000-0000-000000000fff\",\"cantidad\":1}", "retiro", "", 72)))
           .andExpect(status().isConflict());
        mvc.perform(post("/pedidos").with(c).contentType(MediaType.APPLICATION_JSON).content(pedido(ITEMS, "retiro", "", 1)))
           .andExpect(jsonPath("$.mensaje").value("Elige una hora desde 2 horas más."));
        mvc.perform(post("/pedidos").with(c).contentType(MediaType.APPLICATION_JSON).content(pedido(ITEMS, "despacho", "", 72)))
           .andExpect(jsonPath("$.mensaje").value("Escribe la dirección de despacho."));
        // Andrea no puede usar la dirección de Camila
        mvc.perform(post("/pedidos").with(como("fb-andrea-004")).contentType(MediaType.APPLICATION_JSON)
                .content(pedido(ITEMS, "despacho", "\"direccionId\":\"00000000-0000-0000-0000-0000000000d1\",", 72)))
           .andExpect(jsonPath("$.mensaje").value("Esa dirección no es tuya."));
        mvc.perform(post("/pedidos").with(c).contentType(MediaType.APPLICATION_JSON).content(pedido(ITEMS.replace("\"cantidad\":2", "\"cantidad\":99"), "retiro", "", 72)))
           .andExpect(jsonPath("$.mensaje").value("Máximo 20 unidades por producto"));
        // Dirección nueva: se guarda para la clienta
        mvc.perform(post("/pedidos").with(c).contentType(MediaType.APPLICATION_JSON)
                .content(pedido(ITEMS, "despacho", "\"direccionNueva\":{\"calle\":\"Calle de prueba\",\"numero\":\"12\",\"comuna\":\"Puente Alto\"},", 72)))
           .andExpect(status().isCreated());
        mvc.perform(get("/pedidos/direcciones").with(c)).andExpect(jsonPath("$[*].calle", hasItem("Calle de prueba")));
        // En la base la calle va cifrada (la web la recibe descifrada)
        assertThat(db.queryForObject("select count(*) from usuarios.direcciones where calle = 'Calle de prueba'", Integer.class)).isZero();
    }

    @Test @Order(3)
    void pagoRechazadoYDespuesAprobado() throws Exception {
        var r = mvc.perform(post("/pagos").with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"pedido\":\"" + codigo + "\"}"))
           .andExpect(jsonPath("$.token", startsWith("sim-"))).andExpect(jsonPath("$.url", endsWith("/pago/simulado"))).andReturn();
        token = JsonPath.read(r.getResponse().getContentAsString(), "$.token");
        mvc.perform(get("/pagos/simulado/" + token).with(como("fb-andrea-004"))).andExpect(status().isNotFound());   // ajeno
        mvc.perform(get("/pagos/simulado/" + token).with(camila())).andExpect(jsonPath("$.monto").value(28780));
        mvc.perform(post("/pagos/simulado/" + token).with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":false}"))
           .andExpect(jsonPath("$.resultado").value("rechazado"));
        assertThat(db.queryForObject("select estado::text from pedidos.pedidos where codigo = ?", String.class, codigo)).isEqualTo("pendiente_pago");

        // Reintenta y aprueba
        r = mvc.perform(post("/pagos").with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"pedido\":\"" + codigo + "\"}")).andReturn();
        token = JsonPath.read(r.getResponse().getContentAsString(), "$.token");
        mvc.perform(post("/pagos/simulado/" + token).with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":true}"))
           .andExpect(jsonPath("$.resultado").value("aprobado"));
        assertThat(db.queryForObject("select estado::text from pedidos.pedidos where codigo = ?", String.class, codigo)).isEqualTo("pagado");
        assertThat(db.queryForObject("select boleta from pedidos.pagos where token_proveedor = ?", Integer.class, token)).isNotNull();
        // Kafka recibió PEDIDO_PAGADO con lo que necesitan los correos 05 y 13
        ArgumentCaptor<String> msg = ArgumentCaptor.forClass(String.class);
        verify(kafka).send(eq("pedidos.eventos"), eq(codigo), msg.capture());
        assertThat(msg.getValue()).contains("PEDIDO_PAGADO", "camila@gmail.com", "rosa@donarosa.cl", "Torta tres leches, 15 personas", "\"boleta\":", "\"pasteleria_usuario_id\":\"00000000-0000-0000-0000-000000000002\"", "\"aceptar_antes\":\"");
        // Ya no se puede pagar dos veces
        mvc.perform(post("/pagos").with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"pedido\":\"" + codigo + "\"}"))
           .andExpect(status().isConflict());
    }

    @Test @Order(4)
    void retornoDeWebpay() throws Exception {
        mvc.perform(get("/pagos/webpay/retorno").param("TBK_TOKEN", "01ab4a6f7f9e0d6e3c2b1a0f9e8d7c6b"))
           .andExpect(status().isSeeOther()).andExpect(header().string("Location", endsWith("/carrito?pago=anulado")));
        // El mismo token aprobado de nuevo: no paga dos veces, solo redirige
        mvc.perform(post("/pagos/webpay/retorno").param("token_ws", token))
           .andExpect(status().isSeeOther()).andExpect(header().string("Location", endsWith("/pedido/" + codigo + "?pago=aprobado")));
        mvc.perform(get("/pagos/webpay/retorno").param("token_ws", "<script>"))
           .andExpect(header().string("Location", endsWith("/carrito?pago=anulado")));
    }

    @Test @Order(5)
    void tableroDeLaPasteleria() throws Exception {
        mvc.perform(get("/pedidos/panel").with(camila())).andExpect(status().isForbidden());
        mvc.perform(get("/pedidos/panel").with(rosa()))
           .andExpect(jsonPath("$[0].codigo").value(codigo)).andExpect(jsonPath("$[0].estado").value("pagado"))
           .andExpect(jsonPath("$[0].items", hasSize(2))).andExpect(jsonPath("$[0].clienta").value("Camila"))
           .andExpect(jsonPath("$[0].ganancia").value(25790 - 2579))
           // Desglose, avatar revisado, pedidos con esta pastelería y la dirección de despacho (descifrada, en un solo texto)
           .andExpect(jsonPath("$[0].comision").value(2579)).andExpect(jsonPath("$[0].subtotal").value(25790))
           .andExpect(jsonPath("$[0].clienta_avatar").isString()).andExpect(jsonPath("$[0].clienta_colores").isMap())
           .andExpect(jsonPath("$[0].pedidos_contigo").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
           .andExpect(jsonPath("$[0].direccion").isString())
           .andExpect(jsonPath("$[0].dir_calle").doesNotExist());
        String ruta = "/pedidos/panel/" + codigo + "/estado";
        mvc.perform(patch(ruta).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"listo\"}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje").value("Ese pedido está pagado y no puede pasar a listo."));
        for (String e : new String[] {"aceptado", "preparando", "listo", "en_camino", "entregado"}) {
            mvc.perform(patch(ruta).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"" + e + "\"}")).andExpect(status().isNoContent());
        }
        // Correos: aceptado, en camino y entregado (con despacho, "listo" no manda correo; "preparando" tampoco)
        for (String ev : new String[] {"PEDIDO_ACEPTADO", "PEDIDO_EN_CAMINO", "PEDIDO_ENTREGADO"}) {
            verify(kafka).send(eq("pedidos.eventos"), eq(codigo), org.mockito.ArgumentMatchers.contains(ev));
        }
        verify(kafka, org.mockito.Mockito.never()).send(eq("pedidos.eventos"), eq(codigo), org.mockito.ArgumentMatchers.contains("PEDIDO_LISTO"));
        // Ya entregado: la dirección de la clienta deja de mostrarse en el tablero
        mvc.perform(get("/pedidos/panel").with(rosa()))
           .andExpect(jsonPath("$[?(@.codigo == '" + codigo + "')].direccion").value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())));
        // Otra pastelería no lo ve ni lo mueve
        mvc.perform(get("/pedidos/" + codigo).with(como("fb-lila-005"))).andExpect(status().isNotFound());
        mvc.perform(patch(ruta).with(como("fb-lila-005")).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"entregado\"}")).andExpect(status().isNotFound());
        // La clienta ve el historial completo y la boleta
        mvc.perform(get("/pedidos/" + codigo).with(camila()))
           .andExpect(jsonPath("$.estado").value("entregado"))
           .andExpect(jsonPath("$.historial[*].estado", contains("pendiente_pago", "pagado", "aceptado", "preparando", "listo", "en_camino", "entregado")))
           .andExpect(jsonPath("$.boleta").isNumber())
           .andExpect(jsonPath("$.items[*].texto", hasItem("Feliz cumple \"Tomi\"")));
        mvc.perform(get("/pedidos/mios").with(camila())).andExpect(jsonPath("$[0].codigo").value(codigo));

        // La clienta opina (una vez); la pastelería no puede opinar de un pedido ajeno
        mvc.perform(get("/pedidos/" + codigo).with(camila())).andExpect(jsonPath("$.puede_opinar").value(true));
        mvc.perform(post("/pedidos/" + codigo + "/resena").with(como("fb-lila-005")).contentType(MediaType.APPLICATION_JSON).content("{\"estrellas\":1}"))
           .andExpect(status().isNotFound());
        mvc.perform(post("/pedidos/" + codigo + "/resena").with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"estrellas\":7}"))
           .andExpect(status().isBadRequest());
        mvc.perform(post("/pedidos/" + codigo + "/resena").with(camila()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"estrellas\":5,\"texto\":\"Riquísima <script>x</script>\"}"))
           .andExpect(status().isCreated());
        mvc.perform(post("/pedidos/" + codigo + "/resena").with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"estrellas\":4}"))
           .andExpect(status().isConflict());
        mvc.perform(get("/pedidos/" + codigo).with(camila()))
           .andExpect(jsonPath("$.puede_opinar").value(false)).andExpect(jsonPath("$.resena.estrellas").value(5))
           .andExpect(jsonPath("$.resena.texto").value("Riquísima x"));
    }

    /** Crea un pedido de retiro y lo deja pagado (para las pruebas siguientes). */
    String pedidoPagado() throws Exception {
        var r = mvc.perform(post("/pedidos").with(camila()).contentType(MediaType.APPLICATION_JSON).content(pedido(ITEMS, "retiro", "", 72))).andReturn();
        String c = JsonPath.read(r.getResponse().getContentAsString(), "$.codigo");
        r = mvc.perform(post("/pagos").with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"pedido\":\"" + c + "\"}")).andReturn();
        String t = JsonPath.read(r.getResponse().getContentAsString(), "$.token");
        mvc.perform(post("/pagos/simulado/" + t).with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":true}"));
        return c;
    }

    @Test @Order(6)
    void rechazarDevuelveLaPlataYRetiroNoSeDespacha() throws Exception {
        String c = pedidoPagado();
        mvc.perform(patch("/pedidos/panel/" + c + "/estado").with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"cancelado\"}")).andExpect(status().isBadRequest());
        mvc.perform(patch("/pedidos/panel/" + c + "/estado").with(rosa()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"cancelado\",\"motivo\":\"Me quedé sin frambuesas\"}")).andExpect(status().isNoContent());
        mvc.perform(get("/pedidos/" + c).with(camila())).andExpect(jsonPath("$.motivo_rechazo").value("Me quedé sin frambuesas"));
        verify(kafka).send(eq("pedidos.eventos"), eq(c), org.mockito.ArgumentMatchers.contains("PEDIDO_RECHAZADO"));
        assertThat(db.queryForObject("select estado::text from pedidos.pagos where pedido_id = (select id from pedidos.pedidos where codigo = ?) and estado <> 'rechazado'", String.class, c))
            .isEqualTo("reembolsado");
        String c2 = pedidoPagado();
        String ruta = "/pedidos/panel/" + c2 + "/estado";
        for (String e : new String[] {"aceptado", "preparando", "listo"}) mvc.perform(patch(ruta).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"" + e + "\"}"));
        mvc.perform(patch(ruta).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"en_camino\"}"))
           .andExpect(jsonPath("$.mensaje").value("Ese pedido es para retiro: márcalo como entregado."));
    }

    @Test @Order(7)
    void noAceptadoEn15MinutosSeCancelaSolo() throws Exception {
        String c = pedidoPagado();
        db.update("update pedidos.pedidos set aceptar_antes = now() - interval '1 minute' where codigo = ?", c);
        vencimientos.cancelarNoAceptados();
        assertThat(db.queryForObject("select estado::text from pedidos.pedidos where codigo = ?", String.class, c)).isEqualTo("cancelado");
        assertThat(db.queryForObject("select count(*) from pedidos.pagos where pedido_id = (select id from pedidos.pedidos where codigo = ?) and estado = 'reembolsado'", Integer.class, c)).isEqualTo(1);
        // Se avisa a la pastelería (con su usuario) para el celular
        verify(kafka).send(eq("pedidos.eventos"), eq(c), org.mockito.ArgumentMatchers.argThat(m -> m.contains("PEDIDO_VENCIDO") && m.contains("pasteleria_usuario_id")));
    }

    /** A 5 minutos de vencer se avisa una sola vez. */
    @Test @Order(7)
    void avisaUnaVezAntesDeVencer() throws Exception {
        String c = pedidoPagado();
        db.update("update pedidos.pedidos set aceptar_antes = now() + interval '4 minutes' where codigo = ?", c);
        vencimientos.avisarPorVencer();
        vencimientos.avisarPorVencer();
        verify(kafka, org.mockito.Mockito.times(1)).send(eq("pedidos.eventos"), eq(c), org.mockito.ArgumentMatchers.argThat(m -> m.contains("PEDIDO_POR_VENCER") && m.contains("\"minutos\":5")));
        assertThat(db.queryForObject("select aviso_vencer_en is not null from pedidos.pedidos where codigo = ?", Boolean.class, c)).isTrue();
    }

    @Test @Order(8)
    void cadaPasteleriaEligeSuTiempoParaAceptar() throws Exception {
        String ruta = "/pedidos/panel/ajustes";
        mvc.perform(get(ruta).with(camila())).andExpect(status().isForbidden());
        mvc.perform(get(ruta).with(rosa())).andExpect(jsonPath("$.minutosAceptar").value(15));
        // Un tiempo que no está en la lista se rechaza
        mvc.perform(patch(ruta).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"minutosAceptar\":5}")).andExpect(status().isBadRequest());
        mvc.perform(patch(ruta).with(rosa()).contentType(MediaType.APPLICATION_JSON).content("{\"minutosAceptar\":120}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.minutosAceptar").value(120));
        try {
            // El pedido nuevo tiene cerca de 2 horas para aceptarse
            String c = pedidoPagado();
            Double minutos = db.queryForObject("select extract(epoch from aceptar_antes - now()) / 60 from pedidos.pedidos where codigo = ?", Double.class, c);
            assertThat(minutos).isBetween(118.0, 120.5);
        } finally {
            db.update("update catalogo.pastelerias set minutos_aceptar = 15 where slug = 'dona-rosa'");
        }
    }

    @Test @Order(9)
    void unaPasteleriaNoSeCompraASiMisma() throws Exception {
        mvc.perform(post("/pedidos").with(rosa()).contentType(MediaType.APPLICATION_JSON).content(pedido(ITEMS, "retiro", "", 72)))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.mensaje").value("No puedes comprarle a tu propia pastelería."));
    }

    // ------------------------------------------------------------------ hallazgos 1 y 2 de la auditoría

    /** Crea un pedido de retiro sin pagar y devuelve su código. */
    String pedidoSinPagar() throws Exception {
        var r = mvc.perform(post("/pedidos").with(camila()).contentType(MediaType.APPLICATION_JSON).content(pedido(ITEMS, "retiro", "", 72))).andReturn();
        return JsonPath.read(r.getResponse().getContentAsString(), "$.codigo");
    }

    /** Abre el pago de un pedido y devuelve el token. */
    String abrirPago(String c) throws Exception {
        var r = mvc.perform(post("/pagos").with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"pedido\":\"" + c + "\"}")).andReturn();
        return JsonPath.read(r.getResponse().getContentAsString(), "$.token");
    }

    int aprobados(String c) {
        return db.queryForObject("select count(*) from pedidos.pagos where estado = 'aprobado' and pedido_id = (select id from pedidos.pedidos where codigo = ?)", Integer.class, c);
    }

    @Test @Order(20)
    void dosPestanasNoCobranDosVeces() throws Exception {
        String c = pedidoSinPagar();
        String t1 = abrirPago(c);
        String t2 = abrirPago(c);   // segunda pestaña: el pago de la primera queda invalidado
        assertThat(db.queryForObject("select estado::text from pedidos.pagos where token_proveedor = ?", String.class, t1)).isEqualTo("rechazado");
        mvc.perform(post("/pagos/simulado/" + t2).with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":true}"))
           .andExpect(jsonPath("$.resultado").value("aprobado"));
        // La primera pestaña completa su pago después: no se confirma (Transbank lo reversa solo)
        mvc.perform(post("/pagos/simulado/" + t1).with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":true}"))
           .andExpect(jsonPath("$.resultado").value("rechazado"));
        assertThat(aprobados(c)).isEqualTo(1);
    }

    @Test @Order(21)
    void dosConfirmacionesAlMismoTiempoAprobanSoloUna() throws Exception {
        String c = pedidoSinPagar();
        String t1 = abrirPago(c);
        // Un segundo pago abierto al mismo tiempo (como si dos pestañas hubieran llegado juntas)
        db.update("insert into pedidos.pagos (pedido_id, proveedor, token_proveedor, estado, monto) "
                + "select pedido_id, 'webpay', 'sim-carrera-0001', 'iniciado', monto from pedidos.pagos where token_proveedor = ?", t1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var f1 = pool.submit(() -> pagos.terminar(t1, true).resultado());
        var f2 = pool.submit(() -> pagos.terminar("sim-carrera-0001", true).resultado());
        var resultados = java.util.List.of(f1.get(), f2.get());
        pool.shutdown();
        assertThat(resultados).containsExactlyInAnyOrder("aprobado", "rechazado");
        assertThat(aprobados(c)).isEqualTo(1);
    }

    @Test @Order(22)
    void siTransbankNoRespondeQuedaPorConfirmarYSeResuelveDespues() throws Exception {
        String c = pedidoSinPagar();
        String t = abrirPago(c);
        // Transbank no responde al confirmar (corte de red)
        org.mockito.Mockito.doThrow(new RuntimeException("Read timed out")).when(webpay)
            .confirmar(org.mockito.ArgumentMatchers.eq(t), org.mockito.ArgumentMatchers.anyBoolean(), org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString());
        mvc.perform(post("/pagos/simulado/" + t).with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"aprobar\":true}"))
           .andExpect(jsonPath("$.resultado").value("por_confirmar"));
        // No se da por rechazado y no deja pagar otra vez mientras tanto
        assertThat(db.queryForObject("select estado::text from pedidos.pagos where token_proveedor = ?", String.class, t)).isEqualTo("por_confirmar");
        mvc.perform(post("/pagos").with(camila()).contentType(MediaType.APPLICATION_JSON).content("{\"pedido\":\"" + c + "\"}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", startsWith("Estamos confirmando tu pago anterior")));
        mvc.perform(get("/pedidos/" + c).with(camila())).andExpect(jsonPath("$.pago").value("por_confirmar"));
        // Después Transbank dice que sí se autorizó: la tarea lo aprueba
        int monto = db.queryForObject("select monto from pedidos.pagos where token_proveedor = ?", Integer.class, t);
        org.mockito.Mockito.doReturn(new Webpay.Estado("AUTHORIZED", new Webpay.Resultado(true, monto, "123456", c))).when(webpay).estado(t);
        db.update("update pedidos.pagos set revisar_en = now() where token_proveedor = ?", t);
        conciliacion.resolverPendientes();
        assertThat(db.queryForObject("select estado::text from pedidos.pagos where token_proveedor = ?", String.class, t)).isEqualTo("aprobado");
        assertThat(db.queryForObject("select estado::text from pedidos.pedidos where codigo = ?", String.class, c)).isEqualTo("pagado");
        org.mockito.Mockito.reset(webpay);
    }

    @Test @Order(23)
    void reembolsoFallidoSeReintenta() throws Exception {
        String c = pedidoPagado();
        // Transbank falla al devolver la plata
        org.mockito.Mockito.doThrow(new RuntimeException("503 Service Unavailable")).when(webpay)
            .reembolsar(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyInt());
        mvc.perform(patch("/pedidos/panel/" + c + "/estado").with(rosa()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"estado\":\"cancelado\",\"motivo\":\"No alcanzo a prepararlo\"}"))
           .andExpect(status().isNoContent());
        var pago = db.queryForMap("select estado::text estado, intentos, ultimo_error from pedidos.pagos where estado <> 'rechazado' and pedido_id = (select id from pedidos.pedidos where codigo = ?)", c);
        assertThat(pago.get("estado")).isEqualTo("reembolso_pendiente");
        assertThat(pago.get("intentos")).isEqualTo(1);
        assertThat((String) pago.get("ultimo_error")).contains("503");
        mvc.perform(get("/pedidos/" + c).with(camila())).andExpect(jsonPath("$.pago").value("reembolso_pendiente"));
        // Transbank vuelve: el reintento devuelve la plata
        org.mockito.Mockito.reset(webpay);
        db.update("update pedidos.pagos set revisar_en = now() where estado = 'reembolso_pendiente'");
        conciliacion.resolverPendientes();
        assertThat(db.queryForObject("select estado::text from pedidos.pagos where estado <> 'rechazado' and pedido_id = (select id from pedidos.pedidos where codigo = ?)", String.class, c))
            .isEqualTo("reembolsado");
    }

    @Test @Order(24)
    void pedidoCanceladoConPagoAprobadoQuedaParaReembolso() throws Exception {
        // Como si el servicio se hubiera caído justo entre cancelar y devolver la plata
        String c = pedidoPagado();
        db.update("update pedidos.pedidos set estado = 'cancelado' where codigo = ?", c);
        conciliacion.resolverPendientes();
        assertThat(db.queryForObject("select estado::text from pedidos.pagos where estado <> 'rechazado' and pedido_id = (select id from pedidos.pedidos where codigo = ?)", String.class, c))
            .isEqualTo("reembolsado");
    }

    @Test @Order(25)
    void despachoFueraDelRadioNoSeAcepta() throws Exception {
        // Una dirección en Valparaíso (unos 100 km de Doña Rosa)
        db.update("update usuarios.direcciones set ubicacion = ST_MakePoint(-71.62, -33.04)::geography where id = '00000000-0000-0000-0000-0000000000d1'");
        try {
            mvc.perform(post("/pedidos").with(camila()).contentType(MediaType.APPLICATION_JSON)
                    .content(pedido(ITEMS, "despacho", "\"direccionId\":\"00000000-0000-0000-0000-0000000000d1\",", 72)))
               .andExpect(status().isBadRequest())
               .andExpect(jsonPath("$.mensaje", containsString("despacha hasta")));
        } finally {
            db.update("update usuarios.direcciones set ubicacion = ST_MakePoint(-70.5752, -33.611)::geography where id = '00000000-0000-0000-0000-0000000000d1'");
        }
    }

    /** Las pastelerías de prueba no atienden los domingos: si la fecha cae domingo, se corre al lunes. */
    static OffsetDateTime diaQueAtiende(OffsetDateTime f) {
        var chile = java.time.ZoneId.of("America/Santiago");
        while (f.atZoneSameInstant(chile).getDayOfWeek() == java.time.DayOfWeek.SUNDAY) f = f.plusDays(1);
        return f;
    }

    @Test @Order(90)
    void noSePidePausadaNiEnDiasCerrados() throws Exception {
        String rosa = "00000000-0000-0000-0000-0000000000b1";
        var chile = java.time.ZoneId.of("America/Santiago");
        // Un día de semana a unos 4 días (con hora de mediodía en Chile)
        var dia = diaQueAtiende(OffsetDateTime.now().plusDays(4)).atZoneSameInstant(chile).toLocalDate();
        var entrega = dia.atTime(12, 0).atZone(chile).toOffsetDateTime();
        var tamano = db.queryForObject("""
                select t.id::text from catalogo.tamanos_producto t join catalogo.productos p on p.id = t.producto_id
                where p.pasteleria_id = ?::uuid and p.visible and p.eliminado_en is null and p.dias_anticipo <= 3 limit 1""", String.class, rosa);
        String cuerpo = """
            {"items":[{"tamanoId":"%s","cantidad":1}],"tipoEntrega":"retiro","entrega":"%s"}""".formatted(tamano, entrega);
        try {
            // 1. Período cerrado que incluye ese día
            db.update("insert into catalogo.dias_cerrados (pasteleria_id, desde, hasta, motivo) values (?::uuid, ?, ?, 'Vacaciones')", rosa, dia.minusDays(1), dia);
            mvc.perform(post("/pedidos").with(como("fb-camila-003")).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
               .andExpect(status().isBadRequest())
               .andExpect(jsonPath("$.mensaje").value("La pastelería está cerrada ese día (Vacaciones). Elige otra fecha."));
            db.update("delete from catalogo.dias_cerrados where pasteleria_id = ?::uuid", rosa);
            // 2. Pausada
            db.update("update catalogo.pastelerias set pausada = true where id = ?::uuid", rosa);
            mvc.perform(post("/pedidos").with(como("fb-camila-003")).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
               .andExpect(status().isConflict())
               .andExpect(jsonPath("$.mensaje").value("Esta pastelería no está recibiendo pedidos por ahora."));
            db.update("update catalogo.pastelerias set pausada = false where id = ?::uuid", rosa);
            // 3. Domingo (no atiende)
            var domingo = dia.with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.SUNDAY)).atTime(12, 0).atZone(chile).toOffsetDateTime();
            mvc.perform(post("/pedidos").with(como("fb-camila-003")).contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpo.replace(entrega.toString(), domingo.toString())))
               .andExpect(status().isBadRequest())
               .andExpect(jsonPath("$.mensaje").value("La pastelería no atiende ese día de la semana. Elige otra fecha."));
        } finally {
            db.update("delete from catalogo.dias_cerrados where pasteleria_id = ?::uuid", rosa);
            db.update("update catalogo.pastelerias set pausada = false where id = ?::uuid", rosa);
        }
    }

    @Test @Order(91)
    void resumenDelPanel() throws Exception {
        mvc.perform(get("/pedidos/panel/resumen").with(camila())).andExpect(status().isForbidden());
        mvc.perform(get("/pedidos/panel/resumen").with(rosa())).andExpect(status().isOk())
           .andExpect(jsonPath("$.dias", hasSize(7)))
           .andExpect(jsonPath("$.ahora.por_aceptar").isNumber())
           .andExpect(jsonPath("$.masPedidos").isArray())
           .andExpect(jsonPath("$.proximas").isArray())
           // Sin montos: las ganancias están solo en la app
           .andExpect(jsonPath("$..total").doesNotExist())
           .andExpect(jsonPath("$..ganancia").doesNotExist());
    }
}
