package cl.emprendulce.produccion;

import cl.emprendulce.produccion.comun.Persona;
import cl.emprendulce.produccion.merma.MermaCero;
import cl.emprendulce.produccion.produccion.ProduccionDelDia;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Rutas del microservicio (el BFF las publica como /api/produccion/** y /api/merma/**).
 * Todas piden sesión de pastelería con la verificación en dos pasos (FiltroSesion).
 */
@RestController
public class ProduccionControlador {

    private final ProduccionDelDia produccion;
    private final MermaCero merma;

    public ProduccionControlador(ProduccionDelDia produccion, MermaCero merma) {
        this.produccion = produccion;
        this.merma = merma;
    }

    // ---------- Formularios (lo que llega desde la app) ----------

    /** Unidades de un producto para hoy (0 a 999) y si ya está listo. */
    public record Tanda(@Min(0) @Max(999) int unidades, boolean hecho) {}

    /** Lo que sobró, cuántos packs armar y, al publicar, el precio y la hora de retiro (opcionales). */
    public record Packs(@NotNull @Size(min = 1, max = 50) List<@Valid SobraForm> sobras,
                        @Min(1) @Max(20) int packs,
                        @Min(1) @Max(1_000_000) Integer precio,
                        @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "La hora de retiro va como 20:30") String retiroHasta) {}

    public record SobraForm(@NotNull UUID productoId, @Min(0) @Max(500) int cantidad) {}

    // ---------- Producción del día ----------

    /** Lo que hay que hornear hoy, con la sugerencia. */
    @GetMapping("/produccion/hoy")
    public ProduccionDelDia.Hoy hoy(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return produccion.hoy(p);
    }

    /** Guarda unidades y "listo" de un producto (también agrega uno a mano). */
    @PutMapping("/produccion/hoy/{productoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void guardar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID productoId, @Valid @RequestBody Tanda t) {
        produccion.guardar(p, productoId, t.unidades(), t.hecho());
    }

    /** Quita un producto agregado a mano. */
    @DeleteMapping("/produccion/hoy/{productoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID productoId) {
        produccion.quitar(p, productoId);
    }

    /** "Marcar todo como listo". */
    @PostMapping("/produccion/hoy/listo")
    public Map<String, Integer> todoListo(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return Map.of("marcados", produccion.todoListo(p));
    }

    // ---------- Merma Cero ----------

    /** Kilos salvados, productos para elegir lo que sobró y los packs de los últimos 7 días. */
    @GetMapping("/merma/hoy")
    public MermaCero.Hoy mermaHoy(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return merma.hoy(p);
    }

    /** Cómo quedarían los packs (no guarda nada). */
    @PostMapping("/merma/vista-previa")
    public MermaCero.VistaPrevia vistaPrevia(@RequestAttribute(Persona.ATRIBUTO) Persona p, @Valid @RequestBody Packs f) {
        return merma.vistaPrevia(p, sobras(f), f.packs());
    }

    /** Publica los packs (quedan a la venta en la web). */
    @PostMapping("/merma/packs")
    @ResponseStatus(HttpStatus.CREATED)
    public MermaCero.Pack publicar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @Valid @RequestBody Packs f) {
        return merma.publicar(p, sobras(f), f.packs(), f.precio(), f.retiroHasta());
    }

    /** Saca de la venta los packs que quedan. */
    @DeleteMapping("/merma/packs/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retirar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id) {
        merma.retirar(p, id);
    }

    /** Pasa el formulario al formato del servicio. */
    private static List<MermaCero.Sobra> sobras(Packs f) {
        return f.sobras().stream().map(s -> new MermaCero.Sobra(s.productoId(), s.cantidad())).toList();
    }
}
