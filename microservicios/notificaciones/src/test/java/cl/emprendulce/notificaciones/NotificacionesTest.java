package cl.emprendulce.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import cl.emprendulce.notificaciones.config.PropiedadesCorreo;
import cl.emprendulce.notificaciones.correo.Brevo;
import cl.emprendulce.notificaciones.correo.Plantillas;
import cl.emprendulce.notificaciones.eventos.Procesador;
import cl.emprendulce.notificaciones.registro.Bitacora;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** Pruebas sin Kafka ni MongoDB reales: se arman las piezas a mano y se revisa lo que producen. */
class NotificacionesTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir Path carpeta;

    // Propiedades en modo prueba (sin llave de Brevo) o con llave
    PropiedadesCorreo props(String llave) {
        return new PropiedadesCorreo(llave, "no-responder@emprendulce.cl", "Emprendulce",
                "https://emprendulce.cl", "https://emprendulce.cl/correos/img", carpeta.toString());
    }

    // Evento como el que publica Usuarios
    static Map<String, Object> evento(String tipo, String nombre) {
        return Map.of("tipo", tipo, "usuarioId", "u-1", "fecha", "2026-12-21T19:54:00Z",
                "correo", "camila@gmail.com", "nombre", nombre, "codigo", "482913",
                "dispositivo", "Chrome en Windows");
    }

    @Test
    void plantillaDelCodigoQuedaCompletaYSegura() throws Exception {
        Plantillas pl = new Plantillas(props(""), JSON);
        String html = pl.html("02", Map.of("nombre", "<script>alert(1)</script>", "codigo", "482913",
                "codigo_1", "4", "codigo_6", "3", "dispositivo", "Chrome en Windows", "fecha", "hoy", "lugar", "Chile"));
        assertThat(html).doesNotContain("{{");                         // ninguna variable sin reemplazar
        assertThat(html).doesNotContain("<script>alert");              // el nombre malicioso queda como texto
        assertThat(html).contains("&lt;script&gt;");
        assertThat(html).contains("src=\"https://emprendulce.cl/correos/img/logo-emprendulce.png\"");
        assertThat(html).contains("https://emprendulce.cl/cuenta?seguridad=1");
        assertThat(pl.asunto("02", Map.of("codigo", "482913"))).isEqualTo("482913 es tu código de Emprendulce");
        assertThatThrownBy(() -> pl.html("99", Map.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void codigoEnModoPruebaGuardaElCorreoYRegistra() throws Exception {
        PropiedadesCorreo p = props("");
        Bitacora bitacora = mock(Bitacora.class);
        Procesador pr = new Procesador(new Plantillas(p, JSON), new Brevo(RestClient.builder(), p), bitacora, p, mock(cl.emprendulce.notificaciones.push.Avisos.class));

        pr.procesar(evento("CODIGO_SOLICITADO", "Camila Soto"));

        // Quedó un archivo .html con el asunto, el saludo con el primer nombre y cada número en su casilla
        Path archivo;
        try (var s = Files.list(carpeta)) { archivo = s.findFirst().orElseThrow(); }
        assertThat(archivo.getFileName().toString()).endsWith("482913 es tu codigo de Emprendulce.html");
        String html = Files.readString(archivo);
        assertThat(html).contains("Hola, Camila.").contains(">4</td>").contains(">8</td>").contains(">3</td>");
        assertThat(html).contains("lunes 21 de diciembre, 16:54");   // 19:54 UTC = 16:54 en Chile
        verify(bitacora).correo(eq("u-1"), eq("camila@gmail.com"), eq("02-codigo"), eq("enviado"), startsWith("prueba:"));
        verify(bitacora).seguridad("u-1", "codigo_enviado", "Chrome en Windows");
    }

    @Test
    void eventosSinCorreoSoloSeRegistran() throws Exception {
        PropiedadesCorreo p = props("");
        Bitacora bitacora = mock(Bitacora.class);
        Brevo brevo = mock(Brevo.class);
        Procesador pr = new Procesador(new Plantillas(p, JSON), brevo, bitacora, p, mock(cl.emprendulce.notificaciones.push.Avisos.class));
        pr.procesar(evento("CODIGO_FALLIDO", "Camila"));
        pr.procesar(evento("BLOQUEO_15_MIN", "Camila"));
        pr.procesar(evento("TIPO_NUEVO_DESCONOCIDO", "Camila"));
        verifyNoInteractions(brevo);
        verify(bitacora).seguridad("u-1", "codigo_fallido", null);
        verify(bitacora).seguridad("u-1", "bloqueo_15_min", null);
    }

    @Test
    void conLlaveMandaABrevoYGuardaSuId() throws Exception {
        PropiedadesCorreo p = props("llave-de-prueba");
        RestClient.Builder b = RestClient.builder();
        MockRestServiceServer brevoFalso = MockRestServiceServer.bindTo(b).build();
        brevoFalso.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "llave-de-prueba"))
                .andExpect(jsonPath("$.to[0].email").value("camila@gmail.com"))
                .andExpect(jsonPath("$.sender.email").value("no-responder@emprendulce.cl"))
                .andExpect(jsonPath("$.subject").value("Nuevo ingreso a tu cuenta de Emprendulce"))
                .andRespond(withSuccess("{\"messageId\":\"<abc@brevo>\"}", MediaType.APPLICATION_JSON));
        Bitacora bitacora = mock(Bitacora.class);
        new Procesador(new Plantillas(p, JSON), new Brevo(b, p), bitacora, p, mock(cl.emprendulce.notificaciones.push.Avisos.class)).procesar(evento("DISPOSITIVO_NUEVO", "Camila"));
        brevoFalso.verify();
        verify(bitacora).correo("u-1", "camila@gmail.com", "03-nuevo-ingreso", "enviado", "<abc@brevo>");
    }

    @Test
    void siBrevoFallaQuedaRegistradoYSeReintenta() throws Exception {
        PropiedadesCorreo p = props("llave-mala");
        RestClient.Builder b = RestClient.builder();
        MockRestServiceServer.bindTo(b).build().expect(requestTo("https://api.brevo.com/v3/smtp/email")).andRespond(withUnauthorizedRequest());
        Bitacora bitacora = mock(Bitacora.class);
        Procesador pr = new Procesador(new Plantillas(p, JSON), new Brevo(b, p), bitacora, p, mock(cl.emprendulce.notificaciones.push.Avisos.class));
        assertThatThrownBy(() -> pr.procesar(evento("USUARIO_REGISTRADO", "Camila"))).isInstanceOf(Exception.class);
        verify(bitacora).correo("u-1", "camila@gmail.com", "01-bienvenida", "fallido", null);
    }

    @Test
    void bitacoraGuardaComoPidenLosValidadoresDeMongo() {
        MongoTemplate mongo = mock(MongoTemplate.class);
        Bitacora bit = new Bitacora(mongo);
        bit.correo("u-1", "camila@gmail.com", "02-codigo", "enviado", "id-1");
        bit.seguridad("u-1", "codigo_enviado", "Chrome en Windows");
        ArgumentCaptor<Document> doc = ArgumentCaptor.forClass(Document.class);
        verify(mongo).insert(doc.capture(), eq("correos_enviados"));
        assertThat(doc.getValue().getString("para")).isEqualTo("ca****@gmail.com");   // nunca el correo completo
        assertThat(doc.getValue().get("creado_en")).isInstanceOf(java.time.Instant.class);
        verify(mongo).insert(doc.capture(), eq("eventos_seguridad"));
        assertThat(doc.getValue().getString("evento")).isEqualTo("codigo_enviado");
    }

    @Test
    void pedidoPagadoMandaBoletaALaClientaYAvisoALaPasteleria() throws Exception {
        PropiedadesCorreo p = props("");
        Bitacora bitacora = mock(Bitacora.class);
        Procesador pr = new Procesador(new Plantillas(p, JSON), new Brevo(RestClient.builder(), p), bitacora, p, mock(cl.emprendulce.notificaciones.push.Avisos.class));
        pr.procesarPedido(Map.ofEntries(Map.entry("tipo", "PEDIDO_PAGADO"), Map.entry("pedido", "ED-20512"), Map.entry("fecha", "2026-12-21T19:54:00Z"),
                Map.entry("tipo_entrega", "retiro"), Map.entry("entrega_programada", "2026-12-24T17:00:00Z"), Map.entry("subtotal", 25790),
                Map.entry("despacho", 0), Map.entry("comision", 2579), Map.entry("total", 25790), Map.entry("alergia_avisada", "Frutos secos"),
                Map.entry("clienta_nombre", "Camila Soto"), Map.entry("clienta_correo", "camila@gmail.com"), Map.entry("pasteleria", "Pastelería Doña Rosa"),
                Map.entry("pasteleria_direccion", "Av. Concha y Toro 1234, Puente Alto"), Map.entry("pasteleria_nombre", "Rosa Muñoz"),
                Map.entry("pasteleria_correo", "rosa@donarosa.cl"), Map.entry("boleta", 4801),
                Map.entry("items", java.util.List.of(
                        Map.of("nombre", "Torta tres leches, 15 personas", "cantidad", 1, "precio_unitario", 19990, "texto", "Feliz <b>cumple</b>"),
                        Map.of("nombre", "Galletas de avena, Pack de 6", "cantidad", 2, "precio_unitario", 2900)))));
        String boleta, aviso;
        try (var s = Files.list(carpeta)) {
            var archivos = s.map(x -> { try { return Files.readString(x); } catch (Exception e) { return ""; } }).toList();
            boleta = archivos.stream().filter(h -> h.contains("Boleta electrónica")).findFirst().orElseThrow();
            aviso = archivos.stream().filter(h -> h.contains("Tienes un pedido nuevo")).findFirst().orElseThrow();
        }
        assertThat(boleta).contains("N° 0004801", "1 x Torta tres leches, 15 personas", "2 x Galletas de avena, Pack de 6", "$5.800", "$25.790",
                "Retiro en la pastelería", "jueves 24 de diciembre, 14:00", "Feliz &lt;b&gt;cumple&lt;/b&gt;").doesNotContain("{{");
        assertThat(aviso).contains("Camila Soto", "Frutos secos", "- $2.579", "$23.211", "/panel/pedidos");
        verify(bitacora).correo(eq("pedido:ED-20512"), eq("camila@gmail.com"), eq("05-pedido-confirmado"), eq("enviado"), anyString());
        verify(bitacora).correo(eq("pedido:ED-20512"), eq("rosa@donarosa.cl"), eq("13-pedido-nuevo"), eq("enviado"), anyString());
    }

    @Test
    void postulacionesMandanLosCorreos10_11Y12() throws Exception {
        PropiedadesCorreo p = props("");
        Bitacora bitacora = mock(Bitacora.class);
        Procesador pr = new Procesador(new Plantillas(p, JSON), new Brevo(RestClient.builder(), p), bitacora, p, mock(cl.emprendulce.notificaciones.push.Avisos.class));
        pr.procesarPostulacion(Map.of("tipo", "POSTULACION_RECIBIDA", "postulacion", "P-00012", "correo", "andrea@gmail.com",
                "nombre", "Andrea Pérez", "numero", "P-00012", "pasteleria", "Dulzura Andina", "comuna", "Maipú"));
        pr.procesarPostulacion(Map.of("tipo", "POSTULACION_APROBADA", "postulacion", "P-00012", "correo", "andrea@gmail.com",
                "nombre", "Andrea Pérez", "pasteleria", "Dulzura Andina", "producto", "queque de naranja"));
        pr.procesarPostulacion(Map.of("tipo", "POSTULACION_RECHAZADA", "postulacion", "P-00013", "correo", "camila@gmail.com",
                "nombre", "Camila Soto", "pasteleria", "Cami <script>", "motivo", "Falta la resolución sanitaria."));
        java.util.List<String> archivos;
        try (var s = Files.list(carpeta)) {
            archivos = s.map(x -> { try { return Files.readString(x); } catch (Exception e) { return ""; } }).toList();
        }
        assertThat(archivos).anySatisfy(h -> assertThat(h).contains("P-00012", "Dulzura Andina", "Maipú").doesNotContain("{{"));
        assertThat(archivos).anySatisfy(h -> assertThat(h).contains("Querida Andrea", "queque de naranja", "/panel").doesNotContain("{{"));
        assertThat(archivos).anySatisfy(h -> assertThat(h).contains("Falta la resolución sanitaria.", "/postula", "Cami &lt;script&gt;").doesNotContain("{{"));
        verify(bitacora).correo(eq("postulacion:P-00012"), eq("andrea@gmail.com"), eq("11-postulacion-aprobada"), eq("enviado"), anyString());
        verify(bitacora).correo(eq("postulacion:P-00013"), eq("camila@gmail.com"), eq("12-postulacion-rechazada"), eq("enviado"), anyString());
    }

    @Test
    void correosDeLosEstadosDelPedido() throws Exception {
        PropiedadesCorreo p = props("");
        Bitacora bitacora = mock(Bitacora.class);
        Procesador pr = new Procesador(new Plantillas(p, JSON), new Brevo(RestClient.builder(), p), bitacora, p, mock(cl.emprendulce.notificaciones.push.Avisos.class));
        // Datos comunes de un pedido (como los manda Pedidos)
        java.util.function.Function<String, Map<String, Object>> ev = tipo -> Map.ofEntries(Map.entry("tipo", tipo), Map.entry("pedido", "ED-777"),
                Map.entry("tipo_entrega", "despacho"), Map.entry("entrega_programada", "2026-12-24T17:00:00Z"), Map.entry("total", 15990),
                Map.entry("clienta_nombre", "Camila"), Map.entry("clienta_correo", "camila@gmail.com"), Map.entry("pasteleria", "Pastel Suggar"),
                Map.entry("direccion", "Los Aromos 123, Puente Alto"), Map.entry("motivo", "Me quedé sin <b>frambuesas</b>"));
        for (String t : new String[] {"PEDIDO_ACEPTADO", "PEDIDO_EN_CAMINO", "PEDIDO_ENTREGADO", "PEDIDO_RECHAZADO"}) pr.procesarPedido(ev.apply(t));
        java.util.List<String> html;
        try (var s = Files.list(carpeta)) {
            html = s.map(x -> { try { return Files.readString(x); } catch (Exception e) { return ""; } }).toList();
        }
        assertThat(html).anyMatch(h -> h.contains("Tu pedido fue aceptado") && h.contains("/pedido/ED-777"));
        assertThat(html).anyMatch(h -> h.contains("va en camino") && h.contains("Los Aromos 123"));
        assertThat(html).anyMatch(h -> h.contains("/pedido/ED-777#opinar"));
        // El motivo se ve como texto (escapado), con el total a devolver
        assertThat(html).anyMatch(h -> h.contains("Me quedé sin &lt;b&gt;frambuesas&lt;/b&gt;") && h.contains("$15.990"));
    }
}
