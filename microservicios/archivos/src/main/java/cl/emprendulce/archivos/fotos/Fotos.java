package cl.emprendulce.archivos.fotos;

import cl.emprendulce.archivos.comun.ErrorNegocio;
import cl.emprendulce.archivos.comun.Persona;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Guarda y borra las fotos en la carpeta de archivos, y anota su dirección en la base.
 *
 * Cómo quedan en la carpeta:
 *   productos/<id de la pastelería>/<nombre al azar>.webp
 *   pastelerias/<id de la pastelería>/<nombre al azar>.webp
 * El nombre siempre lo pone el servidor (un UUID al azar): nunca se usa el nombre que trae el archivo,
 * así nadie puede escribir fuera de la carpeta ni pisar fotos de otra pastelería.
 */
@Service
public class Fotos {

    private static final Logger log = LoggerFactory.getLogger(Fotos.class);

    /** Dirección pública con la que la web pide la foto (pasa por el BFF). */
    static final String PREFIJO = "/api/archivos/";
    /** Forma exacta de una dirección hecha por este servicio: tipo, pastelería y nombre. */
    private static final Pattern DIRECCION = Pattern.compile(
            "^/api/archivos/(productos|pastelerias)/([0-9a-f-]{36})/([0-9a-f-]{36}\\.webp)$");
    static final Pattern NOMBRE = Pattern.compile("^[0-9a-f-]{36}\\.webp$");
    /** Nombre de un archivo privado de postulación: foto (.webp) o documento (.pdf). */
    static final Pattern NOMBRE_PRIVADO = Pattern.compile("^[0-9a-f-]{36}\\.(webp|pdf)$");
    /** Máximo de archivos por persona en su carpeta de postulación (para que nadie llene el disco). */
    static final int MAXIMO_POSTULACION = 20;
    /** Columnas de pastelerias que guardan fotos, según lo que elija la pastelería. */
    private static final Map<String, String> COLUMNA = Map.of("chef", "foto_chef", "local", "foto_local");

    private final NamedParameterJdbcTemplate db;
    private final Path carpeta;

    public Fotos(NamedParameterJdbcTemplate db, @Value("${emprendulce.carpeta}") String carpeta) {
        this.db = db;
        this.carpeta = Paths.get(carpeta).toAbsolutePath().normalize();
    }

    /**
     * Pone o cambia la foto de un producto.
     * 1. Revisa que el producto sea de esta pastelería.
     * 2. Revisa y limpia la foto.
     * 3. La guarda, anota la dirección en la base y borra la foto anterior.
     */
    public String fotoProducto(Persona p, UUID productoId, byte[] datos) {
        soloPasteleria(p);
        // 1. ¿El producto es suyo?
        List<String> antes = db.queryForList(
                "select coalesce(foto, '') from emprendulce.productos where id = :id and pasteleria_id = :pa and eliminado_en is null",
                Map.of("id", productoId, "pa", p.pasteleriaId()), String.class);
        if (antes.isEmpty()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese producto no existe.");
        // 2 y 3
        String nueva = guardar("productos", p.pasteleriaId(), Webp.revisarYLimpiar(datos).bytes());
        db.update("update emprendulce.productos set foto = :f, actualizado_en = now() where id = :id",
                Map.of("f", nueva, "id", productoId));
        borrarArchivo(antes.get(0));
        return nueva;
    }

    /**
     * Quita la foto principal de un producto.
     * Si tiene fotos de más, la primera de ellas pasa a ser la principal (las demás suben un lugar).
     * Si no tiene, vuelve a verse el dibujo de su categoría.
     */
    @Transactional
    public void quitarFotoProducto(Persona p, UUID productoId) {
        soloPasteleria(p);
        String antes = bloquearProducto(p, productoId);
        List<Map<String, Object>> otras = fotosDe(productoId);
        if (otras.isEmpty()) {
            db.update("update emprendulce.productos set foto = null, actualizado_en = now() where id = :id", Map.of("id", productoId));
        } else {
            // La primera de las de más pasa a principal y sale de la galería
            Map<String, Object> primera = otras.get(0);
            db.update("update emprendulce.productos set foto = :f, actualizado_en = now() where id = :id",
                    Map.of("f", primera.get("foto"), "id", productoId));
            db.update("delete from emprendulce.producto_fotos where id = :id", Map.of("id", primera.get("id")));
            renumerar(productoId);
        }
        borrarArchivo(antes);
    }

    // =====================================================================================
    // Galería: hasta 4 fotos más por producto (en total 5 con la principal)
    // =====================================================================================

    /** Cuántas fotos de más puede tener un producto, aparte de la principal. */
    static final int MAXIMO_FOTOS_EXTRA = 4;

    /** La galería de un producto mío: la principal y las de más, en orden. */
    public Map<String, Object> galeria(Persona p, UUID productoId) {
        soloPasteleria(p);
        List<String> principal = db.queryForList(
                "select coalesce(foto, '') from emprendulce.productos where id = :id and pasteleria_id = :pa and eliminado_en is null",
                Map.of("id", productoId, "pa", p.pasteleriaId()), String.class);
        if (principal.isEmpty()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese producto no existe.");
        String foto = principal.get(0);
        return Map.of("principal", foto.isEmpty() ? "" : foto, "fotos", fotosDe(productoId), "maximo", MAXIMO_FOTOS_EXTRA);
    }

    /**
     * Agrega una foto a la galería.
     * 1. Bloquea el producto (así dos subidas al mismo tiempo no pasan del máximo) y revisa que sea suyo.
     * 2. Si el producto no tiene foto principal, esta pasa a ser la principal.
     * 3. Si no, va al final de las de más (máximo 4).
     */
    @Transactional
    public Map<String, Object> agregarFoto(Persona p, UUID productoId, byte[] datos) {
        soloPasteleria(p);
        String principal = bloquearProducto(p, productoId);
        List<Map<String, Object>> otras = fotosDe(productoId);
        if (!principal.isEmpty() && otras.size() >= MAXIMO_FOTOS_EXTRA) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Cada producto puede tener hasta 5 fotos (la principal y 4 más).");
        }
        String nueva = guardar("productos", p.pasteleriaId(), Webp.revisarYLimpiar(datos).bytes());
        if (principal.isEmpty()) {
            db.update("update emprendulce.productos set foto = :f, actualizado_en = now() where id = :id", Map.of("f", nueva, "id", productoId));
        } else {
            db.update("insert into emprendulce.producto_fotos (producto_id, foto, orden) values (:id, :f, :o)",
                    Map.of("id", productoId, "f", nueva, "o", otras.size() + 1));
        }
        return galeria(p, productoId);
    }

    /** Borra una de las fotos de más (las que vienen después suben un lugar). */
    @Transactional
    public Map<String, Object> borrarFoto(Persona p, UUID productoId, UUID fotoId) {
        soloPasteleria(p);
        bloquearProducto(p, productoId);
        String foto = fotoDeLaGaleria(productoId, fotoId);
        db.update("delete from emprendulce.producto_fotos where id = :id", Map.of("id", fotoId));
        renumerar(productoId);
        borrarArchivo(foto);
        return galeria(p, productoId);
    }

    /**
     * Cambia el orden de las fotos de más. Hay que mandar TODAS sus fotos, cada una una vez, en el orden nuevo
     * (así no queda ninguna perdida ni repetida).
     */
    @Transactional
    public Map<String, Object> ordenar(Persona p, UUID productoId, List<UUID> ids) {
        soloPasteleria(p);
        bloquearProducto(p, productoId);
        List<String> actuales = fotosDe(productoId).stream().map(f -> f.get("id").toString()).sorted().toList();
        List<String> pedidas = ids == null ? List.of() : ids.stream().map(UUID::toString).toList();
        if (!pedidas.stream().sorted().toList().equals(actuales)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Manda todas las fotos del producto, cada una una vez.");
        }
        for (int i = 0; i < pedidas.size(); i++) {
            db.update("update emprendulce.producto_fotos set orden = :o where id = :id and producto_id = :p",
                    Map.of("o", i + 1, "id", UUID.fromString(pedidas.get(i)), "p", productoId));
        }
        return galeria(p, productoId);
    }

    /**
     * Deja una de las fotos de más como la principal.
     * La principal de antes toma su lugar en la galería (no se pierde ninguna foto).
     */
    @Transactional
    public Map<String, Object> hacerPrincipal(Persona p, UUID productoId, UUID fotoId) {
        soloPasteleria(p);
        String principal = bloquearProducto(p, productoId);
        String elegida = fotoDeLaGaleria(productoId, fotoId);
        db.update("update emprendulce.productos set foto = :f, actualizado_en = now() where id = :id", Map.of("f", elegida, "id", productoId));
        if (principal.isEmpty()) {
            db.update("delete from emprendulce.producto_fotos where id = :id", Map.of("id", fotoId));
            renumerar(productoId);
        } else {
            db.update("update emprendulce.producto_fotos set foto = :f where id = :id", Map.of("f", principal, "id", fotoId));
        }
        return galeria(p, productoId);
    }

    /**
     * Bloquea la fila del producto hasta que termine la transacción y revisa que sea de esta pastelería.
     * Devuelve su foto principal ("" si no tiene).
     */
    private String bloquearProducto(Persona p, UUID productoId) {
        List<String> fila = db.queryForList("""
                select coalesce(foto, '') from emprendulce.productos
                where id = :id and pasteleria_id = :pa and eliminado_en is null for update""",
                Map.of("id", productoId, "pa", p.pasteleriaId()), String.class);
        if (fila.isEmpty()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese producto no existe.");
        return fila.get(0);
    }

    /** Las fotos de más de un producto, en orden: [{ id, foto, orden }]. */
    private List<Map<String, Object>> fotosDe(UUID productoId) {
        return db.queryForList("select id, foto, orden from emprendulce.producto_fotos where producto_id = :id order by orden",
                Map.of("id", productoId));
    }

    /** La dirección de una foto de la galería de ESE producto (si es de otro producto, "no existe"). */
    private String fotoDeLaGaleria(UUID productoId, UUID fotoId) {
        List<String> f = db.queryForList("select foto from emprendulce.producto_fotos where id = :id and producto_id = :p",
                Map.of("id", fotoId, "p", productoId), String.class);
        if (f.isEmpty()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa foto no existe.");
        return f.get(0);
    }

    /** Vuelve a numerar las fotos de más 1, 2, 3... sin huecos (después de borrar o sacar una). */
    private void renumerar(UUID productoId) {
        db.update("""
                update emprendulce.producto_fotos f set orden = n.nuevo
                from (select id, row_number() over (order by orden) nuevo from emprendulce.producto_fotos where producto_id = :p) n
                where f.id = n.id""", Map.of("p", productoId));
    }

    /** Pone o cambia la foto de la chef o del local de la pastelería. */
    public String fotoPasteleria(Persona p, String tipo, byte[] datos) {
        soloPasteleria(p);
        String columna = columna(tipo);
        String antes = db.queryForObject("select coalesce(" + columna + ", '') from emprendulce.pastelerias where id = :pa",
                Map.of("pa", p.pasteleriaId()), String.class);
        String nueva = guardar("pastelerias", p.pasteleriaId(), Webp.revisarYLimpiar(datos).bytes());
        db.update("update emprendulce.pastelerias set " + columna + " = :f where id = :pa", Map.of("f", nueva, "pa", p.pasteleriaId()));
        borrarArchivo(antes);
        return nueva;
    }

    /** Quita la foto de la chef o del local. */
    public void quitarFotoPasteleria(Persona p, String tipo) {
        soloPasteleria(p);
        String columna = columna(tipo);
        String antes = db.queryForObject("select coalesce(" + columna + ", '') from emprendulce.pastelerias where id = :pa",
                Map.of("pa", p.pasteleriaId()), String.class);
        db.update("update emprendulce.pastelerias set " + columna + " = null where id = :pa", Map.of("pa", p.pasteleriaId()));
        borrarArchivo(antes);
    }

    /**
     * Guarda un archivo de la postulación de esta persona (cualquier persona con cuenta puede postular).
     * tipo: producto o local (fotos .webp) o resolucion (PDF o foto).
     * Quedan en postulaciones/<id de la persona>/ y NO son públicos: solo el admin los puede ver.
     * Devuelve la ruta, que después se manda junto con el formulario de la postulación.
     */
    public String archivoPostulacion(Persona p, String tipo, byte[] datos) {
        if (!List.of("producto", "local", "resolucion").contains(tipo)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Ese tipo de archivo no corresponde.");
        }
        Path dir = carpeta.resolve("postulaciones").resolve(p.id().toString());
        try (var archivos = Files.exists(dir) ? Files.list(dir) : java.util.stream.Stream.<Path>empty()) {
            if (archivos.count() >= MAXIMO_POSTULACION) {
                throw new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "Subiste demasiados archivos. Envía tu postulación con los que tienes.");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // Un PDF solo vale para la resolución sanitaria; todo lo demás debe ser una foto .webp
        if (Pdf.esPdf(datos)) {
            if (!tipo.equals("resolucion")) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Aquí va una foto, no un PDF.");
            Pdf.revisar(datos);
            return guardar("postulaciones", p.id(), datos, ".pdf");
        }
        return guardar("postulaciones", p.id(), Webp.revisarYLimpiar(datos).bytes(), ".webp");
    }

    /** Busca un archivo privado de postulación para el admin. Devuelve null si no existe o el nombre es raro. */
    public Path buscarPrivado(UUID usuarioId, String nombre) {
        if (!NOMBRE_PRIVADO.matcher(nombre).matches()) return null;
        Path archivo = carpeta.resolve("postulaciones").resolve(usuarioId.toString()).resolve(nombre).normalize();
        if (!archivo.startsWith(carpeta) || !Files.isRegularFile(archivo)) return null;
        return archivo;
    }

    /**
     * Busca el archivo de una foto para entregarlo.
     * Devuelve null si el nombre no tiene la forma esperada o si no existe (la ruta responde 404).
     */
    public Path buscar(String tipo, UUID pasteleriaId, String nombre) {
        if (!NOMBRE.matcher(nombre).matches()) return null;
        Path archivo = carpeta.resolve(tipo).resolve(pasteleriaId.toString()).resolve(nombre).normalize();
        if (!archivo.startsWith(carpeta) || !Files.isRegularFile(archivo)) return null;
        return archivo;
    }

    /**
     * Esta parte escribe la foto con un nombre al azar.
     * Primero la escribe con otro nombre y después la renombra: así nunca queda una foto a medio escribir.
     */
    private String guardar(String tipo, UUID pasteleriaId, byte[] bytes) {
        return guardar(tipo, pasteleriaId, bytes, ".webp");
    }

    /** Igual que el anterior, con la extensión indicada (.webp o .pdf). El nombre siempre es al azar. */
    private String guardar(String tipo, UUID pasteleriaId, byte[] bytes, String extension) {
        String nombre = UUID.randomUUID() + extension;
        try {
            Path dir = Files.createDirectories(carpeta.resolve(tipo).resolve(pasteleriaId.toString()));
            Path temporal = dir.resolve(nombre + ".tmp");
            Files.write(temporal, bytes, StandardOpenOption.CREATE_NEW);
            Files.move(temporal, dir.resolve(nombre), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar la foto", e);
        }
        return PREFIJO + tipo + "/" + pasteleriaId + "/" + nombre;
    }

    /**
     * Esta parte borra el archivo de una foto anterior.
     * Solo borra si la dirección es una de las que hace este servicio (nunca otra cosa de la carpeta).
     * Si falla, la foto vieja queda huérfana pero no rompe nada: se anota en el log.
     */
    private void borrarArchivo(String direccion) {
        if (direccion == null || direccion.isEmpty()) return;
        Matcher m = DIRECCION.matcher(direccion);
        if (!m.matches()) return;
        try {
            Path archivo = carpeta.resolve(m.group(1)).resolve(m.group(2)).resolve(m.group(3)).normalize();
            if (archivo.startsWith(carpeta)) Files.deleteIfExists(archivo);
        } catch (IOException e) {
            log.warn("No se pudo borrar la foto anterior {}: {}", direccion, e.getMessage());
        }
    }

    private static String columna(String tipo) {
        String c = COLUMNA.get(tipo);
        if (c == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige la foto de la chef o la del local.");
        return c;
    }

    private static void soloPasteleria(Persona p) {
        if (!p.esPasteleria()) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Esta parte es solo para pastelerías.");
    }
}
