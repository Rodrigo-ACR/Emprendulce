package cl.emprendulce.catalogo.panel;

import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

/** Reseñas en el panel de la pastelería. FiltroPanel ya revisó token, dos pasos y que sea pastelería. */
@RestController
@RequestMapping("/catalogo/panel/resenas")
public class ResenasControlador {

    private final PanelResenas resenas;

    public ResenasControlador(PanelResenas resenas) {
        this.resenas = resenas;
    }

    /** Mis reseñas: ?filtro=sin-responder (o todas) y ?pagina=0, 1, 2... */
    @GetMapping
    public PanelResenas.Lista listar(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria,
                                     @RequestParam(defaultValue = "todas") String filtro, @RequestParam(defaultValue = "0") int pagina) {
        return resenas.listar(pasteleria, filtro, pagina);
    }

    /** Responde o cambia la respuesta: { "texto": "¡Gracias!" }. Texto vacío = quitar la respuesta. */
    @PutMapping("/{id}/respuesta")
    public PanelResenas.ResenaPanel responder(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria, @PathVariable UUID id,
                                              @RequestBody Map<String, String> cuerpo) {
        return resenas.responder(pasteleria, id, cuerpo.get("texto"));
    }

    /** Quita la respuesta. */
    @DeleteMapping("/{id}/respuesta")
    public PanelResenas.ResenaPanel quitar(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria, @PathVariable UUID id) {
        return resenas.responder(pasteleria, id, null);
    }
}
