package cl.emprendulce.catalogo.panel;

import cl.emprendulce.catalogo.panel.Formularios.CambiarVisible;
import cl.emprendulce.catalogo.panel.Formularios.ProductoForm;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Rutas del panel de la pastelería. FiltroPanel ya revisó token, dos pasos y que sea pastelería. */
@RestController
@RequestMapping("/catalogo/panel/productos")
public class PanelControlador {

    private final PanelProductos panel;

    public PanelControlador(PanelProductos panel) {
        this.panel = panel;
    }

    /** Lista de mis productos. */
    @GetMapping
    public List<PanelProductos.FilaPanel> listar(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria) {
        return panel.listar(pasteleria);
    }

    /** Un producto mío para editarlo. */
    @GetMapping("/{id}")
    public PanelProductos.Edicion leer(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria, @PathVariable UUID id) {
        return panel.leer(pasteleria, id);
    }

    /** Crea un producto. Responde 201 con su id. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> crear(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria,
                                     @RequestAttribute(FiltroPanel.UID) String uid, @Valid @RequestBody ProductoForm f) {
        return Map.of("id", panel.crear(pasteleria, uid, f).toString());
    }

    /** Edita un producto mío. */
    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void editar(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria, @RequestAttribute(FiltroPanel.UID) String uid,
                       @PathVariable UUID id, @Valid @RequestBody ProductoForm f) {
        panel.editar(pasteleria, uid, id, f);
    }

    /** Pausa o muestra un producto. */
    @PatchMapping("/{id}/visible")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void visible(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria, @RequestAttribute(FiltroPanel.UID) String uid,
                        @PathVariable UUID id, @Valid @RequestBody CambiarVisible c) {
        panel.cambiarVisible(pasteleria, uid, id, c.visible());
    }

    /** Elimina un producto mío (borrado suave). */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria, @RequestAttribute(FiltroPanel.UID) String uid,
                         @PathVariable UUID id) {
        panel.eliminar(pasteleria, uid, id);
    }
}
