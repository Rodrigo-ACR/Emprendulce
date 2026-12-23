package cl.emprendulce.archivos.sitio;

import cl.emprendulce.archivos.comun.ErrorNegocio;
import cl.emprendulce.archivos.comun.Persona;
import cl.emprendulce.archivos.fotos.Webp;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * La imagen del banner de la portada, que elige el admin.
 *
 * No usa ninguna base de datos: todo queda en la carpeta de archivos.
 *   sitio/portada/<nombre al azar>.webp   la imagen
 *   sitio/portada/actual                  un texto con el nombre de la imagen que se está usando
 *   sitio/portada/ajuste.json             cómo se acomoda la imagen (posición y zoom) que eligió el admin
 * Cada imagen nueva tiene otro nombre, así el navegador nunca muestra una vieja guardada en caché.
 */
@Service
public class Portada {

    private static final Logger log = LoggerFactory.getLogger(Portada.class);
    /** Dirección pública con la que la web pide la imagen (pasa por el BFF). */
    static final String PREFIJO = "/api/archivos/sitio/portada/";
    static final Pattern NOMBRE = Pattern.compile("^[0-9a-f-]{36}\\.webp$");
    /** Medidas mínimas: el banner es ancho, así que la imagen tiene que ser apaisada. */
    static final int ANCHO_MINIMO = 1000;
    static final int ALTO_MINIMO = 400;

    private final Path carpeta;
    private final JsonMapper json;

    public Portada(@Value("${emprendulce.carpeta}") String carpeta, JsonMapper json) {
        this.carpeta = Paths.get(carpeta).toAbsolutePath().normalize().resolve("sitio").resolve("portada");
        this.json = json;
    }

    /** Cómo está acomodada la imagen ahora. Si no hay ajuste guardado o está dañado, va centrada. */
    public Ajuste ajuste() {
        try {
            Path archivo = carpeta.resolve("ajuste.json");
            if (!Files.isRegularFile(archivo)) return Ajuste.CENTRADO;
            Ajuste a = json.readValue(Files.readAllBytes(archivo), Ajuste.class);
            return a.esValido() ? a : Ajuste.CENTRADO;
        } catch (Exception e) {
            log.warn("No se pudo leer el ajuste del banner: {}", e.getMessage());
            return Ajuste.CENTRADO;
        }
    }

    /**
     * Guarda cómo se acomoda la imagen.
     * 1. Solo el admin.
     * 2. Tiene que haber una imagen puesta (sin imagen no hay nada que acomodar).
     * 3. Los valores tienen que estar en sus rangos.
     */
    public Ajuste ajustar(Persona p, Ajuste a) {
        soloAdmin(p);
        if (leerActual() == null) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Primero sube una imagen para el banner.");
        }
        if (a == null || !a.esValido()) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El ajuste no es válido: posición de 0 a 100 y zoom de 100 a 200.");
        }
        try {
            escribirSeguro(carpeta.resolve("ajuste.json"), json.writeValueAsBytes(a));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar el ajuste del banner", e);
        }
        return a;
    }

    /** Dirección de la imagen actual, o null si el admin no ha puesto ninguna (la web muestra el dibujo). */
    public String actual() {
        String nombre = leerActual();
        return nombre == null ? null : PREFIJO + nombre;
    }

    /**
     * Cambia la imagen del banner.
     * 1. Solo el admin.
     * 2. Revisa y limpia la imagen (que sea webp de verdad, sin datos extra) y que sea apaisada.
     * 3. La guarda con un nombre al azar, cambia el puntero "actual" y borra la anterior.
     */
    public String cambiar(Persona p, byte[] datos) {
        soloAdmin(p);
        // 2. Revisión de la imagen
        Webp.Limpia limpia = Webp.revisarYLimpiar(datos);
        if (limpia.ancho() < ANCHO_MINIMO || limpia.alto() < ALTO_MINIMO) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Para el banner la imagen debe medir al menos 1000 x 400 píxeles.");
        }
        if (limpia.ancho() <= limpia.alto()) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Para el banner usa una imagen horizontal (más ancha que alta).");
        }
        // 3. Guarda la nueva y después cambia el puntero: nunca queda apuntando a algo a medio escribir
        String antes = leerActual();
        String nombre = UUID.randomUUID() + ".webp";
        try {
            Files.createDirectories(carpeta);
            escribirSeguro(carpeta.resolve(nombre), limpia.bytes());
            escribirSeguro(carpeta.resolve("actual"), nombre.getBytes(StandardCharsets.UTF_8));
            // Imagen nueva = parte centrada (el ajuste de la anterior no le sirve)
            Files.deleteIfExists(carpeta.resolve("ajuste.json"));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar la imagen del banner", e);
        }
        borrar(antes);
        log.info("El admin {} cambió la imagen del banner", p.id());
        return PREFIJO + nombre;
    }

    /** Quita la imagen del banner: la web vuelve a mostrar el dibujo de la torta. */
    public void quitar(Persona p) {
        soloAdmin(p);
        String antes = leerActual();
        try {
            Files.deleteIfExists(carpeta.resolve("actual"));
            Files.deleteIfExists(carpeta.resolve("ajuste.json"));
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo quitar la imagen del banner", e);
        }
        borrar(antes);
    }

    /** Busca el archivo para entregarlo. Devuelve null si el nombre es raro o no existe (responde 404). */
    public Path buscar(String nombre) {
        if (!NOMBRE.matcher(nombre).matches()) return null;
        Path archivo = carpeta.resolve(nombre).normalize();
        if (!archivo.startsWith(carpeta) || !Files.isRegularFile(archivo)) return null;
        return archivo;
    }

    /** Esta parte lee el puntero "actual" y revisa que el nombre tenga la forma esperada y exista. */
    private String leerActual() {
        try {
            Path puntero = carpeta.resolve("actual");
            if (!Files.isRegularFile(puntero)) return null;
            String nombre = Files.readString(puntero, StandardCharsets.UTF_8).trim();
            return buscar(nombre) == null ? null : nombre;
        } catch (IOException e) {
            log.warn("No se pudo leer la imagen del banner: {}", e.getMessage());
            return null;
        }
    }

    /** Escribe con un nombre temporal y después renombra (así el cambio es de una sola vez). */
    private static void escribirSeguro(Path destino, byte[] bytes) throws IOException {
        Path temporal = destino.resolveSibling(destino.getFileName() + "." + UUID.randomUUID() + ".tmp");
        Files.write(temporal, bytes, StandardOpenOption.CREATE_NEW);
        Files.move(temporal, destino, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Borra una imagen anterior. Si falla, queda huérfana pero no rompe nada: se anota en el log. */
    private void borrar(String nombre) {
        if (nombre == null) return;
        try {
            Path archivo = buscar(nombre);
            if (archivo != null) Files.deleteIfExists(archivo);
        } catch (IOException e) {
            log.warn("No se pudo borrar la imagen anterior del banner {}: {}", nombre, e.getMessage());
        }
    }

    /** Solo el admin puede cambiar el banner; para cualquier otra persona, la ruta "no existe". */
    private static void soloAdmin(Persona p) {
        if (!"admin".equals(p.rol())) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "No encontramos lo que buscabas.");
    }
}
