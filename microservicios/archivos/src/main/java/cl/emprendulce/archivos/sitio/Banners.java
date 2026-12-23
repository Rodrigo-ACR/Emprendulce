package cl.emprendulce.archivos.sitio;

import cl.emprendulce.archivos.comun.ErrorNegocio;
import cl.emprendulce.archivos.comun.Persona;
import cl.emprendulce.archivos.fotos.Webp;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Los banners de arriba de la portada (un carrusel), que maneja el admin.
 * Hay tres tipos:
 * - "principal": el de siempre ("Lo más rico de tu barrio"), con la imagen y el ajuste de Portada.
 * - "momento": la pastelería del momento. Su contenido se arma solo en la web (foto del local y sus productos).
 * - "propio": los que crea el admin, con su imagen, título, texto, botón y dónde va el texto.
 *
 * No usa base de datos: la lista queda en sitio/banners/banners.json y las imágenes en sitio/banners/<nombre>.webp.
 * Los cambios se escriben de una sola vez (archivo temporal y después renombrar) y de a uno (synchronized).
 */
@Service
public class Banners {

    private static final Logger log = LoggerFactory.getLogger(Banners.class);
    static final String PREFIJO = "/api/archivos/sitio/banners/";
    static final Pattern NOMBRE = Pattern.compile("^[0-9a-f-]{36}\\.webp$");
    /** Cuántos banners propios puede crear el admin (aparte del principal y el del momento). */
    static final int MAXIMO_PROPIOS = 5;
    /**
     * Enlace del botón: solo direcciones de la misma página (/buscar, /p/dona-rosa...). Nunca sitios externos.
     * Ojo: "//otra.cl" también empieza con / pero el navegador lo abre como OTRO sitio, por eso la segunda letra no puede ser /.
     */
    static final Pattern ENLACE = Pattern.compile("^/(?!/)[A-Za-z0-9\\-._~/?=&%]{0,199}$");
    static final List<String> POSICIONES = List.of("izquierda", "centro", "derecha");

    /** Un banner tal como se guarda. En el principal, foto y ajuste salen de Portada (aquí van vacíos). */
    public record Banner(String id, String tipo, boolean activo, String foto, Ajuste ajuste,
                         String titulo, String texto, String boton, String enlace, String posicion) {}

    /** Lo que el admin puede cambiar de un banner (los campos de texto solo aplican a los propios). */
    public record Cambio(Boolean activo, String titulo, String texto, String boton, String enlace, String posicion, Ajuste ajuste) {}

    private final Path carpeta;
    private final JsonMapper json;
    private final Portada portada;

    public Banners(@Value("${emprendulce.carpeta}") String carpeta, JsonMapper json, Portada portada) {
        this.carpeta = Paths.get(carpeta).toAbsolutePath().normalize().resolve("sitio").resolve("banners");
        this.json = json;
        this.portada = portada;
    }

    // ---------------------------------------------------------------- Leer

    /** Para la portada: solo los activos, en su orden, con la foto y el ajuste del principal al día. */
    public List<Banner> publicos() {
        return completar(leer()).stream().filter(Banner::activo).toList();
    }

    /** Para el admin: todos, activos o no. */
    public List<Banner> todos(Persona p) {
        soloAdmin(p);
        return completar(leer());
    }

    // ---------------------------------------------------------------- Cambiar

    /** Crea un banner propio (apagado hasta que tenga imagen y el admin lo active). Máximo 5. */
    public synchronized Banner crear(Persona p, Cambio c) {
        soloAdmin(p);
        List<Banner> lista = new ArrayList<>(leer());
        if (lista.stream().filter(b -> "propio".equals(b.tipo())).count() >= MAXIMO_PROPIOS) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Puedes tener hasta " + MAXIMO_PROPIOS + " banners propios. Borra uno para crear otro.");
        }
        Banner nuevo = revisar(new Banner(UUID.randomUUID().toString(), "propio", false, null, Ajuste.CENTRADO,
                null, null, null, null, "izquierda"), c, true);
        if (nuevo.activo()) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Primero sube la imagen del banner y después actívalo.");
        lista.add(nuevo);
        escribir(lista);
        log.info("El admin {} creó el banner {}", p.id(), nuevo.id());
        return nuevo;
    }

    /** Cambia un banner: activarlo o apagarlo, y en los propios sus textos, enlace, posición y ajuste. */
    public synchronized Banner cambiar(Persona p, String id, Cambio c) {
        soloAdmin(p);
        List<Banner> lista = new ArrayList<>(leer());
        int i = posicion(lista, id);
        Banner b = revisar(lista.get(i), c, "propio".equals(lista.get(i).tipo()));
        // Un banner propio sin imagen no se puede activar (en la portada saldría vacío)
        if (b.activo() && "propio".equals(b.tipo()) && b.foto() == null) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Primero sube la imagen del banner y después actívalo.");
        }
        lista.set(i, b);
        revisarQueQuedeUno(lista);
        escribir(lista);
        return completar(List.of(b)).get(0);
    }

    /** Sube o cambia la imagen de un banner propio (horizontal, al menos 1000 x 400). El ajuste vuelve a centrado. */
    public synchronized Banner cambiarFoto(Persona p, String id, byte[] datos) {
        soloAdmin(p);
        List<Banner> lista = new ArrayList<>(leer());
        int i = posicion(lista, id);
        Banner b = lista.get(i);
        if (!"propio".equals(b.tipo())) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La imagen del banner principal se cambia arriba, en \"Banner principal\".");
        }
        Webp.Limpia limpia = Webp.revisarYLimpiar(datos);
        if (limpia.ancho() < Portada.ANCHO_MINIMO || limpia.alto() < Portada.ALTO_MINIMO) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Para el banner la imagen debe medir al menos 1000 x 400 píxeles.");
        }
        if (limpia.ancho() <= limpia.alto()) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Para el banner usa una imagen horizontal (más ancha que alta).");
        }
        String nombre = UUID.randomUUID() + ".webp";
        try {
            Files.createDirectories(carpeta);
            escribirSeguro(carpeta.resolve(nombre), limpia.bytes());
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar la imagen del banner", e);
        }
        String antes = b.foto();
        Banner nuevo = new Banner(b.id(), b.tipo(), b.activo(), PREFIJO + nombre, Ajuste.CENTRADO,
                b.titulo(), b.texto(), b.boton(), b.enlace(), b.posicion());
        lista.set(i, nuevo);
        escribir(lista);
        borrarImagen(antes);
        return nuevo;
    }

    /** Borra un banner propio y su imagen. El principal y el del momento no se borran (se apagan). */
    public synchronized void borrar(Persona p, String id) {
        soloAdmin(p);
        List<Banner> lista = new ArrayList<>(leer());
        int i = posicion(lista, id);
        Banner b = lista.get(i);
        if (!"propio".equals(b.tipo())) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Este banner no se borra: si no lo quieres, apágalo.");
        }
        lista.remove(i);
        revisarQueQuedeUno(lista);
        escribir(lista);
        borrarImagen(b.foto());
    }

    /** Cambia el orden. Hay que mandar todos los banners, cada uno una vez. */
    public synchronized List<Banner> ordenar(Persona p, List<String> ids) {
        soloAdmin(p);
        List<Banner> lista = leer();
        List<String> actuales = lista.stream().map(Banner::id).sorted().toList();
        if (ids == null || !ids.stream().sorted().toList().equals(actuales)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Manda todos los banners, cada uno una vez.");
        }
        List<Banner> nueva = ids.stream().map(id -> lista.get(posicion(lista, id))).toList();
        escribir(nueva);
        return completar(nueva);
    }

    /** Busca la imagen de un banner para entregarla. null si el nombre es raro o no existe (404). */
    public Path buscar(String nombre) {
        if (!NOMBRE.matcher(nombre).matches()) return null;
        Path archivo = carpeta.resolve(nombre).normalize();
        if (!archivo.startsWith(carpeta) || !Files.isRegularFile(archivo)) return null;
        return archivo;
    }

    // ---------------------------------------------------------------- Ayudantes

    /**
     * Revisa y aplica un cambio sobre un banner. Los textos solo se aceptan en los propios.
     * - titulo: hasta 60, texto: hasta 140, boton: hasta 24 (sin < ni >).
     * - enlace: solo direcciones de la misma página (empiezan con /). Si hay botón, tiene que haber enlace.
     * - posicion: izquierda, centro o derecha.
     */
    private Banner revisar(Banner b, Cambio c, boolean conTextos) {
        if (c == null) return b;
        boolean activo = c.activo() != null ? c.activo() : b.activo();
        if (!conTextos) {
            return new Banner(b.id(), b.tipo(), activo, b.foto(), b.ajuste(), null, null, null, null, null);
        }
        String titulo = c.titulo() != null ? texto(c.titulo(), 60, "El título") : b.titulo();
        String texto = c.texto() != null ? texto(c.texto(), 140, "El texto") : b.texto();
        String boton = c.boton() != null ? texto(c.boton(), 24, "El texto del botón") : b.boton();
        String enlace = c.enlace() != null ? (c.enlace().isBlank() ? null : c.enlace().strip()) : b.enlace();
        if (enlace != null && !ENLACE.matcher(enlace).matches()) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El enlace del botón tiene que ser una página de Emprendulce, por ejemplo /buscar?categoria=tortas.");
        }
        if (boton != null && enlace == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Si el banner tiene botón, dile a qué página lleva.");
        String posicion = c.posicion() != null ? c.posicion() : b.posicion();
        if (!POSICIONES.contains(posicion)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El texto va a la izquierda, al centro o a la derecha.");
        Ajuste ajuste = c.ajuste() != null ? c.ajuste() : b.ajuste();
        if (ajuste != null && !ajuste.esValido()) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El ajuste no es válido: posición de 0 a 100 y zoom de 100 a 200.");
        }
        if (titulo == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El banner necesita un título.");
        return new Banner(b.id(), b.tipo(), activo, b.foto(), ajuste, titulo, texto, boton, enlace, posicion);
    }

    /** Texto corto: sin < ni >, sin espacios de más. Vacío = null. */
    private static String texto(String s, int maximo, String campo) {
        String limpio = s.strip().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) return null;
        if (limpio.length() > maximo) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, campo + " puede tener hasta " + maximo + " letras.");
        if (limpio.matches(".*[<>].*")) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, campo + " no puede tener < ni >.");
        return limpio;
    }

    /** La portada nunca queda sin banners: tiene que quedar al menos uno activo. */
    private static void revisarQueQuedeUno(List<Banner> lista) {
        if (lista.stream().noneMatch(Banner::activo)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Tiene que quedar al menos un banner activo en la portada.");
        }
    }

    /** Le pone al principal la foto y el ajuste que tiene Portada (es su dueño). */
    private List<Banner> completar(List<Banner> lista) {
        return lista.stream().map(b -> "principal".equals(b.tipo())
                ? new Banner(b.id(), b.tipo(), b.activo(), portada.actual(), portada.ajuste(), null, null, null, null, null)
                : b).toList();
    }

    /** Lee la lista. Si no existe todavía (o está dañada), parte con el principal activo y el del momento apagado. */
    private List<Banner> leer() {
        Path archivo = carpeta.resolve("banners.json");
        try {
            if (Files.isRegularFile(archivo)) {
                return json.readValue(Files.readAllBytes(archivo), new TypeReference<List<Banner>>() {});
            }
        } catch (Exception e) {
            log.warn("No se pudo leer la lista de banners, se usa la de partida: {}", e.getMessage());
        }
        return List.of(new Banner("principal", "principal", true, null, null, null, null, null, null, null),
                       new Banner("momento", "momento", false, null, null, null, null, null, null, null));
    }

    private void escribir(List<Banner> lista) {
        try {
            Files.createDirectories(carpeta);
            escribirSeguro(carpeta.resolve("banners.json"), json.writeValueAsBytes(lista));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar la lista de banners", e);
        }
    }

    private static int posicion(List<Banner> lista, String id) {
        for (int i = 0; i < lista.size(); i++) if (lista.get(i).id().equals(id)) return i;
        throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese banner no existe.");
    }

    /** Escribe con un nombre temporal y después renombra (así el cambio es de una sola vez). */
    private static void escribirSeguro(Path destino, byte[] bytes) throws IOException {
        Path temporal = destino.resolveSibling(destino.getFileName() + "." + UUID.randomUUID() + ".tmp");
        Files.write(temporal, bytes, StandardOpenOption.CREATE_NEW);
        Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Borra la imagen de un banner (solo si es una de las de esta carpeta). */
    private void borrarImagen(String direccion) {
        if (direccion == null || !direccion.startsWith(PREFIJO)) return;
        try {
            Path archivo = buscar(direccion.substring(PREFIJO.length()));
            if (archivo != null) Files.deleteIfExists(archivo);
        } catch (IOException e) {
            log.warn("No se pudo borrar la imagen del banner {}: {}", direccion, e.getMessage());
        }
    }

    /** Solo el admin; para cualquier otra persona, la ruta "no existe". */
    private static void soloAdmin(Persona p) {
        if (!"admin".equals(p.rol())) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "No encontramos lo que buscabas.");
    }
}
