package cl.emprendulce.postulaciones.postulaciones;

import cl.emprendulce.postulaciones.comun.Eventos;
import cl.emprendulce.postulaciones.comun.Persona;
import jakarta.validation.Valid;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/postulaciones")
public class PostulacionesControlador {

    private final Postulaciones postulaciones;
    private final Eventos eventos;

    public PostulacionesControlador(Postulaciones postulaciones, Eventos eventos) {
        this.postulaciones = postulaciones;
        this.eventos = eventos;
    }

    /** Envía una postulación. Después de guardarla, avisa a Notificaciones (correo 10). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> postular(@RequestAttribute(Persona.ATRIBUTO) Persona p, @Valid @RequestBody Formularios.NuevaPostulacion f) {
        Postulaciones.Aviso a = postulaciones.postular(p, f);
        eventos.publicar(a.tipo(), a.numero(), a.datos());
        return Map.of("numero", a.numero());
    }

    /** Mi última postulación y su estado. */
    @GetMapping("/mia")
    public Map<String, Object> mia(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return postulaciones.mia(p);
    }

    /** Admin: las que esperan revisión (por defecto) o las ya revisadas (?revisadas=true). */
    @GetMapping("/admin")
    public Map<String, Object> lista(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestParam(defaultValue = "false") boolean revisadas) {
        return postulaciones.lista(p, !revisadas);
    }

    /** Admin: aprueba o rechaza. Después avisa a Notificaciones (correo 11 o 12). */
    @PatchMapping("/admin/{id}")
    public Map<String, Object> decidir(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable UUID id, @Valid @RequestBody Formularios.Decision d) {
        Postulaciones.Aviso a = postulaciones.decidir(p, id, d);
        eventos.publicar(a.tipo(), a.numero(), a.datos());
        return Map.of("estado", a.tipo().equals("POSTULACION_APROBADA") ? "aprobada" : "rechazada", "datos", a.datos());
    }
}
