package cl.emprendulce.archivos.comun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Prueba el modo Supabase con un servidor falso local (no se conecta a internet).
 * Revisa a qué bucket va cada archivo, que las fotos se entreguen por redirección,
 * que lo privado nunca se entregue por enlace y que la clave secreta solo viaje en la cabecera.
 */
class AlmacenSupabaseTest {

    /** Lo que recibió el servidor falso: método, ruta y cabeceras importantes. */
    record Pedido(String metodo, String ruta, String apikey, String tipo, String upsert, String cuerpo) {}

    private HttpServer servidor;
    private final List<Pedido> pedidos = new CopyOnWriteArrayList<>();
    private final Map<String, byte[]> guardados = new ConcurrentHashMap<>();
    private Almacen almacen;
    private final String pid = UUID.randomUUID().toString();
    private final String uid = UUID.randomUUID().toString();

    // Servidor falso: guarda con POST, entrega con GET (400 si no existe, como Supabase), borra con DELETE y lista
    @BeforeEach
    void partir() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", ex -> {
            byte[] cuerpo = ex.getRequestBody().readAllBytes();
            String ruta = ex.getRequestURI().getPath();
            pedidos.add(new Pedido(ex.getRequestMethod(), ruta, ex.getRequestHeaders().getFirst("apikey"),
                    ex.getRequestHeaders().getFirst("Content-Type"), ex.getRequestHeaders().getFirst("x-upsert"),
                    new String(cuerpo, StandardCharsets.UTF_8)));
            byte[] respuesta = "{}".getBytes();
            int codigo = 200;
            if (ruta.startsWith("/storage/v1/object/list/")) {
                respuesta = "[{\"name\":\"a.pdf\"},{\"name\":\"b.webp\"}]".getBytes();
            } else if (ex.getRequestMethod().equals("POST")) {
                if (guardados.containsKey(ruta)) { codigo = 400; respuesta = "{\"statusCode\":\"409\",\"error\":\"Duplicate\"}".getBytes(); }
                else guardados.put(ruta, cuerpo);
            } else if (ex.getRequestMethod().equals("GET")) {
                byte[] b = guardados.get(ruta);
                if (b == null) { codigo = 400; respuesta = "{\"error\":\"not_found\"}".getBytes(); } else respuesta = b;
            } else if (ex.getRequestMethod().equals("DELETE")) {
                guardados.remove(ruta);
            }
            ex.sendResponseHeaders(codigo, respuesta.length);
            ex.getResponseBody().write(respuesta);
            ex.close();
        });
        servidor.start();
        String url = "http://127.0.0.1:" + servidor.getAddress().getPort();
        almacen = new Almacen("target/almacen-prueba", url, "sb_secret_prueba", "fotos", "postulaciones",
                Pattern.compile("^http://127\\.0\\.0\\.1:\\d+$"));
    }

    @AfterEach
    void parar() {
        servidor.stop(0);
    }

    @Test
    void lasFotosVanAlBucketPublicoYSeEntreganPorRedireccion() {
        String clave = "productos/" + pid + "/" + UUID.randomUUID() + ".webp";
        almacen.guardar(clave, new byte[] {1, 2, 3}, "image/webp");
        Pedido p = pedidos.get(0);
        assertThat(p.metodo()).isEqualTo("POST");
        assertThat(p.ruta()).isEqualTo("/storage/v1/object/fotos/" + clave);
        assertThat(p.apikey()).isEqualTo("sb_secret_prueba");
        assertThat(p.tipo()).isEqualTo("image/webp");
        assertThat(p.upsert()).isEqualTo("false");

        var r = almacen.entregarPublica(clave);
        assertThat(r.getStatusCode().value()).isEqualTo(302);
        String destino = r.getHeaders().getLocation().toString();
        assertThat(destino).endsWith("/storage/v1/object/public/fotos/" + clave).doesNotContain("sb_secret");
    }

    @Test
    void lasPostulacionesVanAlBucketPrivadoYNuncaPorEnlace() {
        String nombre = UUID.randomUUID() + ".pdf";
        String clave = "postulaciones/" + uid + "/" + nombre;
        almacen.guardar(clave, "%PDF-prueba".getBytes(), "application/pdf");
        assertThat(pedidos.get(0).ruta()).isEqualTo("/storage/v1/object/postulaciones/" + uid + "/" + nombre);

        // Como foto pública no existe; como privada se descarga aquí y se entrega sin caché
        assertThat(almacen.entregarPublica(clave).getStatusCode().value()).isEqualTo(404);
        var r = almacen.entregarPrivada(clave);
        assertThat(r.getStatusCode().value()).isEqualTo(200);
        assertThat(r.getHeaders().getCacheControl()).isEqualTo("no-store");
        assertThat(r.getHeaders().getFirst("Content-Security-Policy")).startsWith("sandbox");
        // Una que no existe (Supabase responde 400): 404
        assertThat(almacen.entregarPrivada("postulaciones/" + uid + "/" + UUID.randomUUID() + ".pdf").getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void contarPideLaListaDeLaCarpeta() {
        assertThat(almacen.contar("postulaciones/" + uid)).isEqualTo(2);
        Pedido p = pedidos.get(0);
        assertThat(p.ruta()).isEqualTo("/storage/v1/object/list/postulaciones");
        assertThat(p.cuerpo()).contains("\"prefix\":\"" + uid + "\"");
    }

    @Test
    void borrarYClavesRaras() {
        String clave = "sitio/banners/" + UUID.randomUUID() + ".webp";
        almacen.guardar(clave, new byte[] {9}, "image/webp");
        almacen.borrar(clave);
        assertThat(pedidos.get(1).metodo()).isEqualTo("DELETE");
        // Nada fuera de las formas conocidas: ni subir carpetas, ni otros nombres
        assertThatThrownBy(() -> almacen.guardar("../secreto.txt", new byte[] {1}, "text/plain")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> almacen.guardar("productos/" + pid + "/../../x.webp", new byte[] {1}, "image/webp"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(almacen.leer("productos/x/y.webp")).isNull();
        assertThat(almacen.contar("../")).isZero();
    }

    @Test
    void unaUrlQueNoEsDeSupabaseSeQuedaEnElDisco() {
        // Con la regla real: la clave secreta nunca se manda a otra dirección
        assertThat(new Almacen("target/almacen-prueba", "https://evil.example.com", "sb_secret_x", "fotos", "postulaciones", Almacen.URL_SUPABASE).enNube()).isFalse();
        assertThat(new Almacen("target/almacen-prueba", "https://abcdefgh.supabase.co/", "sb_secret_x", "fotos", "postulaciones", Almacen.URL_SUPABASE).enNube()).isTrue();
        assertThat(new Almacen("target/almacen-prueba", "", "", "fotos", "postulaciones", Almacen.URL_SUPABASE).enNube()).isFalse();
    }
}
