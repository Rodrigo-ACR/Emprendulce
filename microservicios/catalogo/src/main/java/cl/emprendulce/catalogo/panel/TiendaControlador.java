package cl.emprendulce.catalogo.panel;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

/** Rutas de "Mi tienda". FiltroPanel ya revisó token, dos pasos y que sea pastelería. */
@RestController
@RequestMapping("/catalogo/panel/tienda")
public class TiendaControlador {

    private final PanelTienda tienda;

    public TiendaControlador(PanelTienda tienda) {
        this.tienda = tienda;
    }

    /** Los datos de mi tienda. */
    @GetMapping
    public PanelTienda.Tienda leer(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria) {
        return tienda.leer(pasteleria);
    }

    /** Guarda historia, tema, despacho y horarios. Devuelve la tienda ya guardada. */
    @PutMapping
    public PanelTienda.Tienda guardar(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria,
                                      @RequestAttribute(FiltroPanel.UID) String uid, @Valid @RequestBody TiendaForm f) {
        return tienda.guardar(pasteleria, uid, f);
    }
}
