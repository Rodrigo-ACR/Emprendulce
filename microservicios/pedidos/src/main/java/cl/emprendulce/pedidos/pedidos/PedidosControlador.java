package cl.emprendulce.pedidos.pedidos;

import cl.emprendulce.pedidos.comun.Persona;
import cl.emprendulce.pedidos.pagos.Pagos;
import cl.emprendulce.pedidos.pedidos.Formularios.*;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/pedidos")
public class PedidosControlador {

    private final Pedidos pedidos;
    private final Pagos pagos;

    public PedidosControlador(Pedidos pedidos, Pagos pagos) {
        this.pedidos = pedidos;
        this.pagos = pagos;
    }

    /** Crea un pedido pendiente de pago. Responde 201 con su id, código y total. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Pedidos.Creado crear(@RequestAttribute(Persona.ATRIBUTO) Persona p, @Valid @RequestBody NuevoPedido f) {
        return pedidos.crear(p, f);
    }

    /** Mis pedidos. */
    @GetMapping("/mios")
    public List<Map<String, Object>> mios(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return pedidos.mios(p);
    }

    /** Mis direcciones guardadas. */
    @GetMapping("/direcciones")
    public List<Map<String, Object>> direcciones(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return pedidos.misDirecciones(p);
    }

    /** Tablero de la pastelería. */
    @GetMapping("/panel")
    public List<Map<String, Object>> tablero(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return pedidos.tablero(p);
    }

    /** Resumen del panel: pedidos de ahora, por día, lo más pedido y próximas entregas (sin montos). */
    @GetMapping("/panel/resumen")
    public Map<String, Object> resumen(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return pedidos.resumen(p);
    }

    /** La pastelería ve cuánto tiempo tiene para aceptar pedidos. */
    @GetMapping("/panel/ajustes")
    public Map<String, Object> ajustes(@RequestAttribute(Persona.ATRIBUTO) Persona p) {
        return pedidos.ajustes(p);
    }

    /** La pastelería cambia ese tiempo (15, 30, 60, 120 o 240 minutos). */
    @PatchMapping("/panel/ajustes")
    public Map<String, Object> cambiarAjustes(@RequestAttribute(Persona.ATRIBUTO) Persona p, @Valid @RequestBody Ajustes a) {
        return pedidos.cambiarAjustes(p, a);
    }

    /** La pastelería cambia el estado. Si rechaza un pedido pagado, se devuelve la plata. */
    @PatchMapping("/panel/{codigo}/estado")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cambiar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String codigo, @Valid @RequestBody CambioEstado c) {
        String antes = pedidos.cambiarEstado(p, codigo, c.estado(), c.motivo());
        if ("cancelado".equals(c.estado()) && "pagado".equals(antes)) pagos.reembolsar(codigo);
    }

    /** La clienta opina de su pedido entregado: { "estrellas": 5, "texto": "...", "productoId": "..." }. */
    @PostMapping("/{codigo}/resena")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> opinar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String codigo, @Valid @RequestBody NuevaResena r) {
        return pedidos.opinar(p, codigo, r);
    }

    /** Detalle (clienta dueña o pastelería que lo recibe). */
    @GetMapping("/{codigo}")
    public Map<String, Object> detalle(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String codigo) {
        return pedidos.detalle(p, codigo);
    }
}
