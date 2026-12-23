package cl.emprendulce.archivos.fotos;

import cl.emprendulce.archivos.comun.ErrorNegocio;
import cl.emprendulce.archivos.comun.Persona;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/archivos")
public class FotosControlador {

    private final Fotos fotos;

    public FotosControlador(Fotos fotos) {
        this.fotos = fotos;
    }

    // ---------- Ver fotos (público) ----------

    /**
     * Entrega una foto.
     * - Como cada foto tiene un nombre al azar que nunca cambia, el navegador la puede guardar por un año.
     * - nosniff: el navegador la trata solo como imagen, aunque alguien intente otra cosa.
     */
    @GetMapping("/{tipo:productos|pastelerias}/{pasteleria}/{nombre}")
    public ResponseEntity<Resource> ver(@PathVariable String tipo, @PathVariable UUID pasteleria, @PathVariable String nombre) {
        Path archivo = fotos.buscar(tipo, pasteleria, nombre);
        if (archivo == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/webp"))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'")
                .body(new FileSystemResource(archivo));
    }

    // ---------- Panel de la pastelería (con sesión) ----------

    /** Sube o cambia la foto de un producto. Devuelve la dirección nueva. */
    @PutMapping(value = "/panel/productos/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> subirProducto(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id,
                                             @RequestParam("foto") MultipartFile foto) throws IOException {
        return Map.of("foto", fotos.fotoProducto(p, id, leer(foto)));
    }

    /** Quita la foto de un producto. */
    @DeleteMapping("/panel/productos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitarProducto(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id) {
        fotos.quitarFotoProducto(p, id);
    }

    // ---------- Galería del producto: hasta 4 fotos más ----------

    /** La galería de un producto mío: { principal, fotos: [{ id, foto, orden }], maximo }. */
    @GetMapping("/panel/productos/{id}/fotos")
    public Map<String, Object> galeria(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id) {
        return fotos.galeria(p, id);
    }

    /** Agrega una foto (si no tiene principal, queda como principal). Devuelve la galería. */
    @PostMapping(value = "/panel/productos/{id}/fotos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> agregarFoto(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id,
                                           @RequestParam("foto") MultipartFile foto) throws IOException {
        return fotos.agregarFoto(p, id, leer(foto));
    }

    /** Borra una de las fotos de más. Devuelve la galería. */
    @DeleteMapping("/panel/productos/{id}/fotos/{fotoId}")
    public Map<String, Object> borrarFoto(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id, @PathVariable UUID fotoId) {
        return fotos.borrarFoto(p, id, fotoId);
    }

    /** Ordena las fotos de más: { "ids": [...] } con todas, en el orden nuevo. Devuelve la galería. */
    @PutMapping("/panel/productos/{id}/fotos/orden")
    public Map<String, Object> ordenar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id,
                                       @RequestBody Map<String, List<UUID>> cuerpo) {
        return fotos.ordenar(p, id, cuerpo.get("ids"));
    }

    /** Deja una de las fotos de más como la principal (la de antes pasa a su lugar). Devuelve la galería. */
    @PostMapping("/panel/productos/{id}/fotos/{fotoId}/principal")
    public Map<String, Object> hacerPrincipal(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id, @PathVariable UUID fotoId) {
        return fotos.hacerPrincipal(p, id, fotoId);
    }

    /** Sube o cambia la foto de la chef (tipo=chef) o del local (tipo=local). */
    @PutMapping(value = "/panel/pastelerias/{tipo}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> subirPasteleria(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String tipo,
                                               @RequestParam("foto") MultipartFile foto) throws IOException {
        return Map.of("foto", fotos.fotoPasteleria(p, tipo, leer(foto)));
    }

    /** Quita la foto de la chef o del local. */
    @DeleteMapping("/panel/pastelerias/{tipo}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitarPasteleria(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String tipo) {
        fotos.quitarFotoPasteleria(p, tipo);
    }

    // ---------- Postulaciones (archivos privados) ----------

    /** Sube una foto o la resolución sanitaria para la postulación de quien está conectada. Devuelve su ruta. */
    @PutMapping(value = "/postulacion/{tipo}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> subirPostulacion(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String tipo,
                                                @RequestParam("archivo") MultipartFile archivo) throws IOException {
        if (archivo.getSize() > Pdf.MAXIMO_BYTES) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El archivo pesa más de 5 MB.");
        return Map.of("ruta", fotos.archivoPostulacion(p, tipo, archivo.getBytes()));
    }

    /**
     * El admin ve un archivo de una postulación.
     * - Solo el rol admin; para cualquier otra persona, el archivo "no existe".
     * - Sin guardar en caché (son documentos privados) y con sandbox: el navegador no ejecuta nada.
     */
    @GetMapping("/admin/postulaciones/{usuario}/{nombre}")
    public ResponseEntity<Resource> verPrivado(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID usuario,
                                               @PathVariable String nombre) {
        Path archivo = "admin".equals(p.rol()) ? fotos.buscarPrivado(usuario, nombre) : null;
        if (archivo == null) return ResponseEntity.notFound().build();
        boolean pdf = nombre.endsWith(".pdf");
        return ResponseEntity.ok()
                .contentType(pdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType("image/webp"))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox; default-src 'none'; img-src 'self'; style-src 'unsafe-inline'")
                .header("Content-Disposition", "inline; filename=\"" + nombre + "\"")
                .body(new FileSystemResource(archivo));
    }

    /** Lee el archivo subido, cortando antes si pesa más de 2 MB (para no cargar archivos enormes en memoria). */
    private static byte[] leer(MultipartFile foto) throws IOException {
        if (foto.getSize() > Webp.MAXIMO_BYTES) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La foto pesa más de 2 MB.");
        return foto.getBytes();
    }
}
