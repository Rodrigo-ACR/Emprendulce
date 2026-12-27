package cl.emprendulce.notificaciones.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import cl.emprendulce.notificaciones.config.PropiedadesCorreo;
import cl.emprendulce.notificaciones.correo.Brevo;
import cl.emprendulce.notificaciones.correo.Plantillas;
import cl.emprendulce.notificaciones.eventos.Procesador;
import cl.emprendulce.notificaciones.registro.Bitacora;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** Avisos al celular sin Firebase ni MongoDB reales. */
class AvisosTest {

    static final JsonMapper JSON = JsonMapper.builder().build();
    @TempDir Path carpeta;

    /** Una llave RSA de prueba (cada vez nueva; nunca una real). */
    static KeyPair llaves() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        return g.generateKeyPair();
    }

    /** Firma el JWT, lo cambia por un token de acceso una sola vez y manda dos avisos con él. */
    @Test
    void firmaYMandaConFcm() throws Exception {
        KeyPair k = llaves();
        RestClient.Builder b = RestClient.builder();
        MockRestServiceServer srv = MockRestServiceServer.bindTo(b).build();
        Fcm.Cuenta cuenta = new Fcm.Cuenta("emprendulce-prueba", "avisos@emprendulce-prueba.iam.gserviceaccount.com", k.getPrivate(), "https://oauth2.prueba/token");
        Fcm fcm = new Fcm(b, JSON, cuenta, Clock.fixed(Instant.parse("2026-12-26T12:00:00Z"), ZoneOffset.UTC), "https://fcm.prueba");

        // 1. Pide el token de acceso con un JWT firmado por la llave (se revisa la firma con la llave pública)
        srv.expect(requestTo("https://oauth2.prueba/token")).andExpect(method(HttpMethod.POST))
           .andExpect(r -> {
               String form = URLDecoder.decode(((org.springframework.mock.http.client.MockClientHttpRequest) r).getBodyAsString(), StandardCharsets.UTF_8);
               String jwt = form.replaceAll(".*assertion=([^&]+).*", "$1");
               String[] partes = jwt.split("\\.");
               assertThat(firmaValida(k, partes)).isTrue();
               String datos = new String(Base64.getUrlDecoder().decode(partes[1]), StandardCharsets.UTF_8);
               assertThat(datos).contains("\"scope\":\"" + Fcm.ALCANCE + "\"").contains("\"exp\":" + (Instant.parse("2026-12-26T12:00:00Z").getEpochSecond() + 3600));
               assertThat(form).contains("grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer");
           })
           .andRespond(withSuccess("{\"access_token\":\"acceso-123\",\"expires_in\":3599}", MediaType.APPLICATION_JSON));
        // 2. Dos avisos con el mismo token de acceso
        for (int i = 0; i < 2; i++) {
            srv.expect(requestTo("https://fcm.prueba/v1/projects/emprendulce-prueba/messages:send"))
               .andExpect(header("Authorization", "Bearer acceso-123"))
               .andExpect(jsonPath("$.message.token").value("token-de-prueba-123456789"))
               .andExpect(jsonPath("$.message.notification.title").value("Pedido nuevo ED-20512"))
               .andExpect(jsonPath("$.message.data.enlace").value("pedido:ED-20512"))
               .andExpect(jsonPath("$.message.android.notification.channel_id").value("pedidos"))
               .andRespond(withSuccess("{\"name\":\"projects/x/messages/1\"}", MediaType.APPLICATION_JSON));
        }
        // 3. Un celular que desinstaló la app
        srv.expect(requestTo("https://fcm.prueba/v1/projects/emprendulce-prueba/messages:send"))
           .andRespond(withStatus(HttpStatus.NOT_FOUND).body("{\"error\":{\"status\":\"NOT_FOUND\",\"details\":[{\"errorCode\":\"UNREGISTERED\"}]}}").contentType(MediaType.APPLICATION_JSON));
        for (int i = 0; i < 2; i++) {
            assertThat(fcm.enviar("token-de-prueba-123456789", "Pedido nuevo ED-20512", "Camila pidió 2 productos",
                    Map.of("enlace", "pedido:ED-20512"), "pedidos")).isEqualTo(Fcm.Resultado.ENVIADO);
        }
        assertThat(fcm.enviar("token-viejo-12345678901", "x", "y", Map.of(), "pedidos")).isEqualTo(Fcm.Resultado.TOKEN_INVALIDO);
        srv.verify();
    }

    /** Revisa la firma del JWT con la llave pública. */
    static boolean firmaValida(KeyPair k, String[] partes) {
        try {
            Signature s = Signature.getInstance("SHA256withRSA");
            s.initVerify(k.getPublic());
            s.update((partes[0] + "." + partes[1]).getBytes(StandardCharsets.US_ASCII));
            return s.verify(Base64.getUrlDecoder().decode(partes[2]));
        } catch (Exception e) {
            return false;
        }
    }

    /** Sin archivo de cuenta de servicio: modo prueba, no llama a nadie. */
    @Test
    void sinCuentaEsModoPrueba() {
        Fcm fcm = new Fcm(RestClient.builder(), JSON, carpeta.resolve("no-existe.json").toString());
        assertThat(fcm.activo()).isFalse();
        assertThat(fcm.enviar("token-de-prueba-123456789", "a", "b", Map.of(), "pedidos")).isEqualTo(Fcm.Resultado.PRUEBA);
        assertThat(Fcm.leerCuenta(JSON, "")).isNull();
    }

    /** El aviso queda en el historial y se manda a cada celular; el token inválido se borra. */
    @Test
    void avisarGuardaYBorraTokensMalos() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        Fcm fcm = mock(Fcm.class);
        when(mongo.find(any(Query.class), eq(Document.class), eq(Avisos.DISPOSITIVOS))).thenReturn(List.of(
                new Document("token", "token-bueno-1234567890"), new Document("token", "token-malo-12345678901")));
        when(fcm.enviar(eq("token-bueno-1234567890"), any(), any(), any(), any())).thenReturn(Fcm.Resultado.ENVIADO);
        when(fcm.enviar(eq("token-malo-12345678901"), any(), any(), any(), any())).thenReturn(Fcm.Resultado.TOKEN_INVALIDO);

        int n = new Avisos(mongo, fcm).avisar("u-1", "stock_bajo", "Se está acabando: Harina", "x".repeat(600), "inventario", "inventario");

        assertThat(n).isEqualTo(1);
        ArgumentCaptor<Document> doc = ArgumentCaptor.forClass(Document.class);
        verify(mongo).insert(doc.capture(), eq(Avisos.HISTORIAL));
        assertThat(doc.getValue().getString("tipo")).isEqualTo("stock_bajo");
        assertThat(doc.getValue().getBoolean("leida")).isFalse();
        assertThat(doc.getValue().getString("cuerpo")).hasSize(500).endsWith("...");   // el validador acepta hasta 500
        assertThat(doc.getValue().getString("enlace")).isEqualTo("inventario");
        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongo).remove(q.capture(), eq(Avisos.DISPOSITIVOS));
        assertThat(q.getValue().getQueryObject().getString("token")).isEqualTo("token-malo-12345678901");
    }

    /** Los eventos de pedidos y producción terminan en el aviso correcto para la pastelería. */
    @Test
    void eventosMandanAvisos() throws Exception {
        PropiedadesCorreo p = new PropiedadesCorreo("", "no-responder@emprendulce.cl", "Emprendulce", "https://emprendulce.cl", "https://emprendulce.cl/img", carpeta.toString());
        Avisos avisos = mock(Avisos.class);
        Bitacora bitacora = mock(Bitacora.class);
        Procesador pr = new Procesador(new Plantillas(p, JSON), new Brevo(RestClient.builder(), p), bitacora, p, avisos);

        Map<String, Object> pedido = new java.util.HashMap<>(Map.of("pedido", "ED-20512", "pasteleria_usuario_id", "u-rosa",
                "clienta_nombre", "Camila Soto", "clienta_correo", "camila@gmail.com", "pasteleria", "Doña Rosa",
                "entrega_programada", "2026-12-24T17:00:00Z", "aceptar_antes", "2026-12-24T13:05:00Z", "total", 25990,
                "items", List.of(Map.of("cantidad", 2, "nombre", "Torta", "precio_unitario", 9990))));
        pedido.put("tipo", "PEDIDO_PAGADO");
        pr.procesarPedido(pedido);
        verify(avisos).avisar("u-rosa", "pedido_nuevo", "Pedido nuevo ED-20512",
                "Camila pidió 2 productos para el jueves 24 de diciembre, 14:00. Acéptalo antes de las 10:05.", "pedido:ED-20512", "pedidos");

        pedido.put("tipo", "PEDIDO_POR_VENCER");
        pedido.put("minutos", 5);
        pr.procesarPedido(pedido);
        verify(avisos).avisar(eq("u-rosa"), eq("pedido_por_vencer"), eq("Quedan 5 minutos para aceptar ED-20512"), contains("Camila"), eq("pedido:ED-20512"), eq("pedidos"));

        // Vencido: aviso a la pastelería y correo 18 a la clienta
        pedido.put("tipo", "PEDIDO_VENCIDO");
        pr.procesarPedido(pedido);
        verify(avisos).avisar(eq("u-rosa"), eq("pedido_vencido"), eq("Se canceló ED-20512"), any(), eq("pedido:ED-20512"), eq("pedidos"));
        verify(bitacora).correo(eq("pedido:ED-20512"), eq("camila@gmail.com"), eq("18-pedido-rechazado"), eq("enviado"), any());

        pr.procesarProduccion(Map.of("tipo", "INSUMO_POR_ACABARSE", "usuarioId", "u-rosa", "insumo", "Harina", "stock", "2", "unidad", "kg"));
        verify(avisos).avisar("u-rosa", "stock_bajo", "Se está acabando: Harina", "Quedan 2 kg. Súmalo al pedido del proveedor.", "inventario", "inventario");

        pr.procesarProduccion(Map.of("tipo", "RESUMEN_DEL_DIA", "usuarioId", "u-rosa", "pedidosHoy", 5, "productosHoy", 3, "insumosBajos", List.of("Huevos", "Manjar")));
        verify(avisos).avisar("u-rosa", "resumen_dia", "Buenos días, hoy tienes 5 pedidos", "Hornear: 3 productos. Por acabarse: Huevos y Manjar.", "produccion", "resumen");
    }
}
