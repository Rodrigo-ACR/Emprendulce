package cl.emprendulce.archivos.sitio;

import cl.emprendulce.archivos.comun.ErrorNegocio;
import cl.emprendulce.archivos.comun.Persona;
import cl.emprendulce.archivos.fotos.Webp;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** Rutas de la imagen del banner de la portada. */
@RestController
@RequestMapping("/archivos")
public class PortadaControlador {

    private final Portada portada;

    public PortadaControlador(Portada portada) {
        this.portada = portada;
    }

    /**
     * Cuál es la imagen del banner ahora y cómo va acomodada. Público.
     * { "foto": "/api/archivos/sitio/portada/...", "ajuste": { "x": 50, "y": 50, "zoom": 100 } }
     * o { "foto": null, "ajuste": ... } si no hay imagen (la web muestra el dibujo).
     */
    @GetMapping("/sitio/portada")
    public ResponseEntity<Map<String, Object>> cual() {
        Map<String, Object> r = new HashMap<>();   // HashMap porque Map.of no acepta null
        r.put("foto", portada.actual());
        r.put("ajuste", portada.ajuste());
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofSeconds(60)).cachePublic()).body(r);
    }

    /** Entrega la imagen. Como cada una tiene un nombre al azar que no cambia, el navegador la guarda por un año. */
    @GetMapping("/sitio/portada/{nombre}")
    public ResponseEntity<Resource> ver(@PathVariable String nombre) {
        Path archivo = portada.buscar(nombre);
        if (archivo == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("image/webp"))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "default-src 'none'")
                .body(new FileSystemResource(archivo));
    }

    /** El admin sube o cambia la imagen del banner. Devuelve la dirección nueva. */
    @PutMapping(value = "/admin/portada", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> cambiar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestParam("foto") MultipartFile foto) throws IOException {
        // Esta parte corta antes de leer si pesa más de 2 MB (para no cargar archivos enormes en memoria)
        if (foto.getSize() > Webp.MAXIMO_BYTES) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La foto pesa más de 2 MB.");
        return Map.of("foto", portada.cambiar(p, foto.getBytes()));
    }

    /** El admin guarda cómo se acomoda la imagen (posición y zoom). Devuelve el ajuste guardado. */
    @PutMapping("/admin/portada/ajuste")
    public Ajuste ajustar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestBody Ajuste ajuste) {
        return portada.ajustar(p, ajuste);
    }

    /** El admin quita la imagen del banner (vuelve el dibujo). */
    @DeleteMapping("/admin/portada")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitar(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        portada.quitar(p);
    }
}
