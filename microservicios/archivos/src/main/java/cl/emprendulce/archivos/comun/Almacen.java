package cl.emprendulce.archivos.comun;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Dónde quedan guardadas las fotos y los documentos.
 *
 * Tiene dos modos y el resto del servicio no sabe cuál se usa:
 * - Disco (por defecto): la carpeta de archivos, como siempre (en Docker, 3.Proyecto\archivos).
 * - Supabase Storage: si el .env trae SUPABASE_URL y SUPABASE_CLAVE_SECRETA.
 *     Las fotos van al bucket público (la web las pide directo a Supabase).
 *     Las postulaciones van al bucket PRIVADO: nadie las puede abrir desde afuera; este servicio las descarga
 *     con la clave secreta y se las entrega solo al admin (la clave nunca sale de aquí).
 *
 * Cada archivo tiene una "clave" (su ruta), por ejemplo productos/<pastelería>/<nombre>.webp.
 * Solo se aceptan claves con la forma exacta que arma este servicio (nombres al azar), así nadie
 * puede leer ni escribir otra cosa, ni en el disco ni en la nube.
 */
@Component
public class Almacen {

    private static final Logger log = LoggerFactory.getLogger(Almacen.class);

    /** Las únicas formas de clave que existen. */
    static final Pattern CLAVE = Pattern.compile(
            "^(?:(productos|pastelerias|postulaciones)/[0-9a-f-]{36}/[0-9a-f-]{36}\\.(?:webp|pdf)|sitio/(?:portada|banners)/[0-9a-f-]{36}\\.webp)$");
    /** Dirección válida de un proyecto de Supabase (para no mandar la clave secreta a otro sitio). */
    static final Pattern URL_SUPABASE = Pattern.compile("^https://[a-z0-9-]{3,63}\\.supabase\\.co$");
    /** Nombre válido de un bucket. */
    static final Pattern BUCKET = Pattern.compile("^[a-z0-9-]{3,63}$");
    private static final String CARPETA_PRIVADA = "postulaciones/";

    private final Path carpeta;
    private final String url;           // null = modo disco
    private final String clave;
    private final String bucketFotos;
    private final String bucketPrivado;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final JsonMapper json = JsonMapper.builder().build();

    /** El que usa Spring: lee la configuración del .env (a través de application.yml). */
    @org.springframework.beans.factory.annotation.Autowired
    public Almacen(@Value("${emprendulce.carpeta}") String carpeta,
                   @Value("${emprendulce.supabase.url:}") String url,
                   @Value("${emprendulce.supabase.clave:}") String clave,
                   @Value("${emprendulce.supabase.bucket-fotos:fotos}") String bucketFotos,
                   @Value("${emprendulce.supabase.bucket-privado:postulaciones}") String bucketPrivado) {
        this(carpeta, url, clave, bucketFotos, bucketPrivado, URL_SUPABASE);
    }

    /**
     * Arma el almacén.
     * 1. Si falta la URL o la clave: modo disco.
     * 2. Si la URL no es de Supabase o los buckets tienen nombres raros: avisa en el log y queda en disco
     *    (así la clave secreta nunca se manda a una dirección equivocada).
     * urlValida: en las pruebas se usa otra (un servidor falso local).
     */
    Almacen(String carpeta, String url, String clave, String bucketFotos, String bucketPrivado, Pattern urlValida) {
        this.carpeta = Paths.get(carpeta).toAbsolutePath().normalize();
        String u = url == null ? "" : url.trim().replaceAll("/+$", "");
        String k = clave == null ? "" : clave.trim();
        boolean hayNube = !u.isEmpty() && !k.isEmpty();
        if (hayNube && (!urlValida.matcher(u).matches() || !BUCKET.matcher(bucketFotos).matches() || !BUCKET.matcher(bucketPrivado).matches())) {
            log.error("SUPABASE_URL o los nombres de bucket no son válidos (la URL debe ser https://<proyecto>.supabase.co). Se usa el disco.");
            hayNube = false;
        }
        this.url = hayNube ? u : null;
        this.clave = hayNube ? k : null;
        this.bucketFotos = bucketFotos;
        this.bucketPrivado = bucketPrivado;
        log.info("Archivos guardados en: {}", hayNube ? "Supabase Storage (" + u + ")" : "disco (" + this.carpeta + ")");
    }

    /** true si se está usando Supabase. */
    public boolean enNube() {
        return url != null;
    }

    // ---------------------------------------------------------------- Guardar, leer, borrar

    /** Guarda un archivo. En el disco: nombre temporal y después se renombra (nunca queda a medio escribir). */
    public void guardar(String claveArchivo, byte[] bytes, String tipoContenido) {
        revisar(claveArchivo);
        if (enNube()) {
            // Supabase: POST al bucket que corresponde, sin pisar (x-upsert false: los nombres son al azar)
            HttpRequest pedido = pedido(rutaObjeto(claveArchivo))
                    .header("Content-Type", tipoContenido)
                    .header("x-upsert", "false")
                    .header("cache-control", "max-age=31536000")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(bytes)).build();
            HttpResponse<String> r = enviar(pedido);
            if (r.statusCode() / 100 != 2) throw falla("guardar", claveArchivo, r);
            return;
        }
        try {
            Path destino = ruta(claveArchivo);
            Files.createDirectories(destino.getParent());
            Path temporal = destino.resolveSibling(destino.getFileName() + "." + UUID.randomUUID() + ".tmp");
            Files.write(temporal, bytes, StandardOpenOption.CREATE_NEW);
            Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el archivo", e);
        }
    }

    /** Lee un archivo (null si no existe). Se usa para los privados y para copiar del disco a la nube. */
    public byte[] leer(String claveArchivo) {
        if (!CLAVE.matcher(claveArchivo).matches()) return null;
        if (enNube()) {
            HttpRequest pedido = pedido(rutaObjeto(claveArchivo)).GET().build();
            try {
                HttpResponse<byte[]> r = http.send(pedido, HttpResponse.BodyHandlers.ofByteArray());
                if (r.statusCode() == 200) return r.body();
                if (r.statusCode() == 400 || r.statusCode() == 404) return null;   // Supabase responde 400 cuando no existe
                throw new IllegalStateException("Supabase respondió " + r.statusCode() + " al leer " + claveArchivo);
            } catch (IOException e) {
                throw new UncheckedIOException("No se pudo leer de Supabase", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Se interrumpió la lectura", e);
            }
        }
        Path archivo = ruta(claveArchivo);
        try {
            return Files.isRegularFile(archivo) ? Files.readAllBytes(archivo) : null;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Borra un archivo. Si falla, queda huérfano pero no rompe nada: se anota en el log. */
    public void borrar(String claveArchivo) {
        if (claveArchivo == null || !CLAVE.matcher(claveArchivo).matches()) return;
        try {
            if (enNube()) {
                HttpResponse<String> r = enviar(pedido(rutaObjeto(claveArchivo)).DELETE().build());
                if (r.statusCode() / 100 != 2 && r.statusCode() != 400 && r.statusCode() != 404) {
                    log.warn("Supabase no borró {}: respondió {}", claveArchivo, r.statusCode());
                }
            } else {
                Files.deleteIfExists(ruta(claveArchivo));
            }
        } catch (IOException | RuntimeException e) {
            log.warn("No se pudo borrar {}: {}", claveArchivo, e.getMessage());
        }
    }

    /**
     * Cuántos archivos hay en una carpeta (por ejemplo postulaciones/<persona>), para poner un máximo.
     * En Supabase se pide la lista de esa carpeta (máximo 100, que sobra).
     */
    public int contar(String carpetaClave) {
        if (!carpetaClave.matches("^(productos|pastelerias|postulaciones)/[0-9a-f-]{36}$")) return 0;
        if (enNube()) {
            boolean privada = carpetaClave.startsWith(CARPETA_PRIVADA);
            String bucket = privada ? bucketPrivado : bucketFotos;
            String prefijo = privada ? carpetaClave.substring(CARPETA_PRIVADA.length()) : carpetaClave;
            String cuerpo = "{\"prefix\":\"" + prefijo + "\",\"limit\":100,\"offset\":0}";   // prefijo ya revisado: solo letras, números y guiones
            HttpResponse<String> r = enviar(pedido("/storage/v1/object/list/" + bucket)
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(cuerpo)).build());
            if (r.statusCode() / 100 != 2) throw falla("listar", carpetaClave, r);
            JsonNode lista = json.readTree(r.body());
            return lista.isArray() ? lista.size() : 0;
        }
        Path dir = carpeta.resolve(carpetaClave).normalize();
        if (!dir.startsWith(carpeta) || !Files.isDirectory(dir)) return 0;
        try (Stream<Path> s = Files.list(dir)) {
            return (int) s.filter(f -> !f.getFileName().toString().endsWith(".tmp")).count();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---------------------------------------------------------------- Entregar a la web

    /**
     * Entrega una foto PÚBLICA (nombre al azar que nunca cambia: el navegador la guarda por un año).
     * - Disco: el archivo tal cual.
     * - Supabase: una redirección a la dirección pública del bucket de fotos (la descarga la hace Supabase).
     */
    public ResponseEntity<Resource> entregarPublica(String claveArchivo) {
        if (!CLAVE.matcher(claveArchivo).matches() || claveArchivo.startsWith(CARPETA_PRIVADA)) return ResponseEntity.notFound().build();
        CacheControl unAno = CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable();
        if (enNube()) {
            return ResponseEntity.status(HttpStatus.FOUND).cacheControl(unAno)
                    .header(HttpHeaders.LOCATION, url + "/storage/v1/object/public/" + bucketFotos + "/" + codificar(claveArchivo)).build();
        }
        Path archivo = ruta(claveArchivo);
        if (!Files.isRegularFile(archivo)) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/webp"))
                .cacheControl(unAno)
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'")
                .body(new FileSystemResource(archivo));
    }

    /**
     * Entrega un archivo PRIVADO (postulaciones). Quien llama ya revisó que sea el admin.
     * Siempre pasa por aquí (nunca un enlace a Supabase): sin caché y con sandbox, el navegador no ejecuta nada.
     */
    public ResponseEntity<Resource> entregarPrivada(String claveArchivo) {
        if (!CLAVE.matcher(claveArchivo).matches() || !claveArchivo.startsWith(CARPETA_PRIVADA)) return ResponseEntity.notFound().build();
        byte[] bytes = leer(claveArchivo);
        if (bytes == null) return ResponseEntity.notFound().build();
        String nombre = claveArchivo.substring(claveArchivo.lastIndexOf('/') + 1);
        boolean pdf = nombre.endsWith(".pdf");
        return ResponseEntity.ok()
                .contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType("image/webp"))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox; default-src 'none'; img-src 'self'; style-src 'unsafe-inline'")
                .header("Content-Disposition", "inline; filename=\"" + nombre + "\"")
                .body(new ByteArrayResource(bytes));
    }

    // ---------------------------------------------------------------- Pasar del disco a Supabase

    /**
     * Copia a Supabase todo lo que hay en la carpeta del disco (solo archivos con clave válida).
     * Si un archivo ya estaba arriba, se salta. Devuelve { copiados, yaEstaban, conError }.
     */
    public int[] copiarDiscoANube() {
        if (!enNube()) throw new IllegalStateException("Faltan SUPABASE_URL y SUPABASE_CLAVE_SECRETA en el .env");
        int[] cuenta = new int[3];
        if (!Files.isDirectory(carpeta)) return cuenta;
        try (Stream<Path> todos = Files.walk(carpeta)) {
            List<Path> archivos = todos.filter(Files::isRegularFile).toList();
            for (Path a : archivos) {
                String claveArchivo = carpeta.relativize(a).toString().replace('\\', '/');
                if (!CLAVE.matcher(claveArchivo).matches()) continue;   // banners.json, ajuste.json, temporales: se quedan en el disco
                String tipo = claveArchivo.endsWith(".pdf") ? "application/pdf" : "image/webp";
                try {
                    guardar(claveArchivo, Files.readAllBytes(a), tipo);
                    cuenta[0]++;
                } catch (IllegalStateException e) {
                    if (e.getMessage() != null && (e.getMessage().contains(" 409") || e.getMessage().contains("Duplicate"))) cuenta[1]++;
                    else { cuenta[2]++; log.warn("No se copió {}: {}", claveArchivo, e.getMessage()); }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return cuenta;
    }

    // ---------------------------------------------------------------- Ayudantes

    /** Rechaza cualquier clave que no tenga la forma exacta. */
    private static void revisar(String claveArchivo) {
        if (claveArchivo == null || !CLAVE.matcher(claveArchivo).matches()) {
            throw new IllegalArgumentException("Clave de archivo no válida");
        }
    }

    /** Ruta en el disco, siempre dentro de la carpeta. */
    private Path ruta(String claveArchivo) {
        Path p = carpeta.resolve(claveArchivo).normalize();
        if (!p.startsWith(carpeta)) throw new IllegalArgumentException("Ruta fuera de la carpeta");
        return p;
    }

    /** Ruta del objeto en Supabase: las postulaciones van al bucket privado (sin repetir la carpeta). */
    private String rutaObjeto(String claveArchivo) {
        if (claveArchivo.startsWith(CARPETA_PRIVADA)) {
            return "/storage/v1/object/" + bucketPrivado + "/" + codificar(claveArchivo.substring(CARPETA_PRIVADA.length()));
        }
        return "/storage/v1/object/" + bucketFotos + "/" + codificar(claveArchivo);
    }

    /**
     * Pedido a Supabase con la clave secreta.
     * Las claves nuevas (sb_secret_...) van en "apikey"; las antiguas (service_role, un JWT) también en Authorization.
     */
    private HttpRequest.Builder pedido(String ruta) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url + ruta)).timeout(Duration.ofSeconds(30)).header("apikey", clave);
        if (clave.startsWith("eyJ")) b.header("Authorization", "Bearer " + clave);
        return b;
    }

    /** Envía y devuelve la respuesta como texto (errores de red como excepción). */
    private HttpResponse<String> enviar(HttpRequest pedido) {
        try {
            return http.send(pedido, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo conectar con Supabase", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió el pedido a Supabase", e);
        }
    }

    /** Error con lo que respondió Supabase (sin la clave, que nunca va en los mensajes). */
    private static IllegalStateException falla(String que, String claveArchivo, HttpResponse<String> r) {
        String cuerpo = r.body() == null ? "" : r.body();
        return new IllegalStateException("Supabase respondió " + r.statusCode() + " al " + que + " " + claveArchivo + ": "
                + cuerpo.substring(0, Math.min(200, cuerpo.length())));
    }

    /** Codifica cada parte de la ruta para la URL (las claves ya son seguras, pero por si acaso). */
    private static String codificar(String ruta) {
        StringBuilder s = new StringBuilder();
        for (String parte : ruta.split("/")) {
            if (!s.isEmpty()) s.append('/');
            s.append(URLEncoder.encode(parte, StandardCharsets.UTF_8));
        }
        return s.toString();
    }
}
