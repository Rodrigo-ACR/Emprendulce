package cl.emprendulce.archivos.sitio;

import cl.emprendulce.archivos.comun.ErrorNegocio;
import cl.emprendulce.archivos.comun.Persona;
import cl.emprendulce.archivos.fotos.Webp;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Rutas de los banners de la portada: verlos es público; crearlos y cambiarlos es del admin. */
@RestController
@RequestMapping("/archivos")
public class BannersControlador {

    private final Banners banners;

    public BannersControlador(Banners banners) {
        this.banners = banners;
    }

    /** Los banners activos, en orden (para la portada). */
    @GetMapping("/sitio/banners")
    public ResponseEntity<List<Banners.Banner>> publicos() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic()).body(banners.publicos());
    }

    /** La imagen de un banner propio (nombre al azar que no cambia: el navegador la guarda por un año). */
    @GetMapping("/sitio/banners/{nombre}")
    public ResponseEntity<Resource> imagen(@PathVariable String nombre) {
        Path archivo = banners.buscar(nombre);
        if (archivo == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("image/webp"))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header("X-Content-Type-Options", "nosniff").header("Content-Security-Policy", "default-src 'none'")
                .body(new FileSystemResource(archivo));
    }

    /** Todos los banners, activos o no (admin). */
    @GetMapping("/admin/banners")
    public List<Banners.Banner> todos(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return banners.todos(p);
    }

    /** Crea un banner propio (queda apagado hasta tener imagen). Responde 201. */
    @PostMapping("/admin/banners")
    @ResponseStatus(HttpStatus.CREATED)
    public Banners.Banner crear(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestBody Banners.Cambio c) {
        return banners.crear(p, c);
    }

    /** Cambia un banner (activo, textos, enlace, posición, ajuste). */
    @PutMapping("/admin/banners/{id}")
    public Banners.Banner cambiar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String id, @RequestBody Banners.Cambio c) {
        return banners.cambiar(p, id, c);
    }

    /** Sube o cambia la imagen de un banner propio. */
    @PutMapping(value = "/admin/banners/{id}/foto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Banners.Banner foto(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String id,
                               @RequestParam("foto") MultipartFile foto) throws IOException {
        if (foto.getSize() > Webp.MAXIMO_BYTES) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La foto pesa más de 2 MB.");
        return banners.cambiarFoto(p, id, foto.getBytes());
    }

    /** Borra un banner propio. Responde 204. */
    @DeleteMapping("/admin/banners/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void borrar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String id) {
        banners.borrar(p, id);
    }

    /** Cambia el orden: { "ids": [...] } con todos. */
    @PutMapping("/admin/banners/orden")
    public List<Banners.Banner> ordenar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestBody Map<String, List<String>> cuerpo) {
        return banners.ordenar(p, cuerpo.get("ids"));
    }
}
