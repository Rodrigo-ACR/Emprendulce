package cl.emprendulce.catalogo.panel;

import java.util.Map;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

/** Avisos del panel de la pastelería. FiltroPanel ya revisó token, dos pasos y que sea pastelería. */
@RestController
@RequestMapping("/catalogo/panel/avisos")
public class AvisosControlador {

    private final PanelAvisos avisos;

    public AvisosControlador(PanelAvisos avisos) {
        this.avisos = avisos;
    }

    /** Lo que conviene revisar: productos sin foto, reseñas sin responder, tienda pausada, perfil incompleto... */
    @GetMapping
    public Map<String, Object> avisos(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria) {
        return avisos.avisos(pasteleria);
    }
}
