package cl.emprendulce.bff.agregados;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

/**
 * La parte "a la medida del frontend" del BFF.
 *
 * El resto del BFF reenvía cada ruta /api/... a su microservicio. Estas rutas, en cambio, juntan en UNA respuesta
 * lo que una pantalla de la web necesita de varios microservicios:
 * - /api/bff/inicio : la portada (imagen del banner, categorías, destacados, packs y pastelerías), sin sesión.
 * - /api/bff/cuenta : "Mi cuenta" (mis datos, mis pedidos y mi postulación), con sesión.
 *
 * Las consultas a los microservicios van en paralelo. Si una falla o demora más de 4 segundos, el resto igual llega
 * y la que faltó se informa en "faltan" (así la pantalla muestra lo que sí hay en vez de quedar en blanco).
 */
@RestController
@RequestMapping("/api/bff")
public class Agregados {

    private static final Logger log = LoggerFactory.getLogger(Agregados.class);
    private static final Duration ESPERA = Duration.ofSeconds(4);

    private final WebClient catalogo;
    private final WebClient usuarios;
    private final WebClient pedidos;
    private final WebClient postulaciones;
    private final WebClient archivos;

    public Agregados(@Value("${CATALOGO_URI:http://localhost:8082}") String catalogoUri,
                     @Value("${USUARIOS_URI:http://localhost:8081}") String usuariosUri,
                     @Value("${PEDIDOS_URI:http://localhost:8083}") String pedidosUri,
                     @Value("${POSTULACIONES_URI:http://localhost:8086}") String postulacionesUri,
                     @Value("${ARCHIVOS_URI:http://localhost:8084}") String archivosUri) {
        this.catalogo = WebClient.create(catalogoUri);
        this.usuarios = WebClient.create(usuariosUri);
        this.pedidos = WebClient.create(pedidosUri);
        this.postulaciones = WebClient.create(postulacionesUri);
        this.archivos = WebClient.create(archivosUri);
    }

    /**
     * Portada de la web: 5 consultas a Catálogo y 2 a Archivos (imagen del banner principal y lista de banners), en paralelo.
     * lat y lng (opcionales) sirven para ordenar packs y pastelerías por cercanía.
     * El navegador la puede guardar 60 segundos (es la misma para todos).
     */
    @GetMapping("/inicio")
    public Mono<ResponseEntity<Map<String, Object>>> inicio(@RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng) {
        String punto = lat != null && lng != null && Math.abs(lat) <= 90 && Math.abs(lng) <= 180 ? "lat=" + lat + "&lng=" + lng : "";
        return juntar(Map.of(
                "portada", pedir(archivos, "/archivos/sitio/portada", null),
                // Banners de arriba (los activos, en orden): principal, pastelería del momento y los propios del admin
                "banners", pedir(archivos, "/archivos/sitio/banners", null),
                "categorias", pedir(catalogo, "/catalogo/categorias", null),
                "destacados", pedir(catalogo, "/catalogo/productos?orden=estrellas&tamano=8", null),
                "packs", pedir(catalogo, "/catalogo/packs" + (punto.isEmpty() ? "" : "?" + punto), null),
                "pastelerias", pedir(catalogo, "/pastelerias" + (punto.isEmpty() ? "" : "?" + punto), null),
                // Vitrinas: cada pastelería con hasta 3 productos, la "del momento" primero
                "vitrinas", pedir(catalogo, "/catalogo/vitrinas" + (punto.isEmpty() ? "" : "?" + punto), null)))
            .map(r -> ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic()).body(r));
    }

    /**
     * "Mi cuenta": mis datos (Usuarios), mis pedidos (Pedidos) y mi postulación (Postulaciones).
     * Reenvía el mismo token: cada microservicio revisa la sesión y sus permisos por su cuenta.
     */
    @GetMapping("/cuenta")
    public Mono<ResponseEntity<Map<String, Object>>> cuenta(@RequestHeader(HttpHeaders.AUTHORIZATION) String token) {
        return juntar(Map.of(
                "usuario", pedir(usuarios, "/usuarios/yo", token),
                "pedidos", pedir(pedidos, "/pedidos/mios", token),
                "postulacion", pedir(postulaciones, "/postulaciones/mia", token)))
            .map(r -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(r));
    }

    /** Una consulta GET a un microservicio (con el token si hay). Si falla, devuelve vacío y lo anota en el log. */
    private Mono<Object> pedir(WebClient cliente, String ruta, String token) {
        return cliente.get().uri(ruta)
                .headers(h -> { if (token != null) h.set(HttpHeaders.AUTHORIZATION, token); })
                .retrieve().bodyToMono(Object.class)
                .timeout(ESPERA)
                .onErrorResume(e -> {
                    log.warn("El BFF no pudo traer {}: {}", ruta, e.getMessage());
                    return Mono.empty();
                });
    }

    /**
     * Junta varias consultas en paralelo en un solo objeto { nombre: datos, ..., faltan: [nombres que fallaron] }.
     */
    private Mono<Map<String, Object>> juntar(Map<String, Mono<Object>> consultas) {
        List<String> nombres = new ArrayList<>(consultas.keySet());
        List<Mono<Map.Entry<String, Object>>> lista = nombres.stream()
                .map(n -> consultas.get(n).map(v -> Map.entry(n, v)).defaultIfEmpty(Map.entry(n, Faltante.MARCA)))
                .toList();
        return Mono.zip(lista, partes -> {
            Map<String, Object> salida = new LinkedHashMap<>();
            List<String> faltan = new ArrayList<>();
            for (Object o : partes) {
                @SuppressWarnings("unchecked") Map.Entry<String, Object> e = (Map.Entry<String, Object>) o;
                if (e.getValue() == Faltante.MARCA) {
                    faltan.add(e.getKey());
                    salida.put(e.getKey(), null);
                } else {
                    salida.put(e.getKey(), e.getValue());
                }
            }
            salida.put("faltan", faltan);
            return salida;
        });
    }

    /** Marca interna para "esta consulta no llegó" (Mono.zip no acepta nulos). */
    private enum Faltante { MARCA }
}
