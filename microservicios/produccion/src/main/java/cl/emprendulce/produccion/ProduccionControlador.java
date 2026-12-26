package cl.emprendulce.produccion;

import cl.emprendulce.produccion.comun.Persona;
import cl.emprendulce.produccion.ganancias.Ganancias;
import cl.emprendulce.produccion.inventario.Inventario;
import cl.emprendulce.produccion.merma.MermaCero;
import cl.emprendulce.produccion.produccion.ProduccionDelDia;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/**
 * Rutas del microservicio (el BFF las publica como /api/produccion/**, /api/merma/** y /api/ganancias/**).
 * Todas piden sesión de pastelería con la verificación en dos pasos (FiltroSesion).
 */
@RestController
public class ProduccionControlador {

    private final ProduccionDelDia produccion;
    private final MermaCero merma;
    private final Ganancias ganancias;
    private final Inventario inventario;

    public ProduccionControlador(ProduccionDelDia produccion, MermaCero merma, Ganancias ganancias, Inventario inventario) {
        this.produccion = produccion;
        this.merma = merma;
        this.ganancias = ganancias;
        this.inventario = inventario;
    }

    // ---------- Formularios (lo que llega desde la app) ----------

    /** Unidades de un producto para hoy (0 a 999) y si ya está listo. */
    public record Tanda(@Min(0) @Max(999) int unidades, boolean hecho) {}

    /** Lo que sobró, cuántos packs armar y, al publicar, el precio y la hora de retiro (opcionales). */
    public record Packs(@NotNull @Size(min = 1, max = 50) List<@Valid SobraForm> sobras,
                        @Min(1) @Max(20) int packs,
                        @Min(1) @Max(1_000_000) Integer precio,
                        @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "La hora de retiro va como 20:30") String retiroHasta) {}

    /** Un insumo del inventario: nombre, unidad (g, kg, ml, l o unidad), stock, mínimo, costo por unidad y vencimiento opcional. */
    public record InsumoForm(@NotBlank @Size(max = 60) String nombre,
                             @NotNull @Pattern(regexp = "^(g|kg|ml|l|unidad)$", message = "Elige una unidad: g, kg, ml, l o unidad.") String unidad,
                             @DecimalMin("0") @DecimalMax("99999999") double stock,
                             @DecimalMin("0") @DecimalMax("99999999") double minimo,
                             @Min(0) @Max(10_000_000) int costo,
                             LocalDate venceEn) {}

    /** Cuánto sumar (positivo) o restar (negativo) al stock. */
    public record AjusteForm(@DecimalMin("-99999999") @DecimalMax("99999999") double cantidad) {}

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

    // ---------- Ganancias ----------

    /** Ventas, comisión y ganancia de un mes ("2026-12"; sin mes = el actual). */
    @GetMapping("/ganancias")
    public Ganancias.Resumen ganancias(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestParam(required = false) String mes) {
        return ganancias.resumen(p, mes);
    }

    /** Pasa el formulario al formato del servicio. */
    private static List<MermaCero.Sobra> sobras(Packs f) {
        return f.sobras().stream().map(s -> new MermaCero.Sobra(s.productoId(), s.cantidad())).toList();
    }

    // ---------- Inventario ----------

    /** Insumos con el aviso de los que se están acabando. */
    @GetMapping("/inventario")
    public Inventario.Resumen inventario(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return inventario.ver(p);
    }

    /** Agrega un insumo. */
    @PostMapping("/inventario")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, UUID> crearInsumo(@RequestAttribute(Persona.ATRIBUTO) Persona p, @Valid @RequestBody InsumoForm f) {
        return Map.of("id", inventario.crear(p, f.nombre(), f.unidad(), f.stock(), f.minimo(), f.costo(), f.venceEn()));
    }

    /** Edita un insumo. */
    @PutMapping("/inventario/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editarInsumo(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id, @Valid @RequestBody InsumoForm f) {
        inventario.editar(p, id, f.nombre(), f.unidad(), f.stock(), f.minimo(), f.costo(), f.venceEn());
    }

    /** Suma o resta al stock; devuelve el stock nuevo. */
    @PostMapping("/inventario/{id}/ajuste")
    public Map<String, Double> ajustarInsumo(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id, @Valid @RequestBody AjusteForm f) {
        return Map.of("stock", inventario.ajustar(p, id, f.cantidad()));
    }

    /** Borra un insumo (y lo saca de las recetas). */
    @DeleteMapping("/inventario/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminarInsumo(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id) {
        inventario.eliminar(p, id);
    }
}
