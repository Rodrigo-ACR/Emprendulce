package cl.emprendulce.reportes.admin;

import cl.emprendulce.reportes.comun.Persona;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/reportes")
public class ReportesControlador {

    private final Cifras cifras;
    private final Moderacion moderacion;

    public ReportesControlador(Cifras cifras, Moderacion moderacion) {
        this.cifras = cifras;
        this.moderacion = moderacion;
    }

    public record CambioPasteleria(Boolean verificada, String estado) {}
    public record AccionResena(@NotBlank String accion) {}
    public record Reporte(@NotBlank(message = "Elige un motivo") @Size(max = 40) String motivo) {}

    // ---------- Admin ----------

    /** Resumen del mes para la portada del panel. */
    @GetMapping("/admin/resumen")
    public Map<String, Object> resumen(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return cifras.resumen(p);
    }

    /** Comisiones y ventas por categoría (periodo: semana, mes o anio). */
    @GetMapping("/admin/comisiones")
    public Map<String, Object> comisiones(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestParam(defaultValue = "mes") String periodo) {
        return cifras.comisiones(p, periodo);
    }

    /** Pastelerías, con búsqueda por nombre o comuna y filtro por estado. */
    @GetMapping("/admin/pastelerias")
    public List<Map<String, Object>> pastelerias(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestParam(required = false) String q,
                                                 @RequestParam(required = false) String estado) {
        return moderacion.pastelerias(p, q, estado);
    }

    /** Verificar o quitar el sello, y suspender o reactivar. */
    @PatchMapping("/admin/pastelerias/{id}")
    public Map<String, Object> cambiarPasteleria(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id, @RequestBody CambioPasteleria c) {
        return moderacion.cambiarPasteleria(p, id, c.verificada(), c.estado());
    }

    /** Reseñas reportadas por revisar. */
    @GetMapping("/admin/resenas")
    public List<Map<String, Object>> reportadas(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return moderacion.reportadas(p);
    }

    /** Ocultar o mantener una reseña reportada. */
    @PatchMapping("/admin/resenas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void moderar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id, @Valid @RequestBody AccionResena a) {
        moderacion.moderarResena(p, id, a.accion());
    }

    // ---------- Cualquier persona con cuenta ----------

    /** Motivos para reportar (para armar los botones). */
    @GetMapping("/resenas/motivos")
    public List<String> motivos() {
        return Moderacion.MOTIVOS;
    }

    /** Reporta una reseña: la marca para que el admin la revise (no la esconde). */
    @PostMapping("/resenas/{id}/reportar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reportar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id, @Valid @RequestBody Reporte r) {
        moderacion.reportar(p, id, r.motivo());
    }
}
