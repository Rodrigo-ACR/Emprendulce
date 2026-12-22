package cl.emprendulce.catalogo.panel;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

/** Lo que manda el formulario "Mi tienda", con sus reglas. */
public record TiendaForm(
        @Size(max = 1500, message = "La historia puede tener hasta 1500 letras") String historia,
        @NotNull @Pattern(regexp = "frutilla-crema|chocolate-caramelo|macaron", message = "Elige uno de los temas") String tema,
        @NotNull(message = "Elige hasta dónde despachas") @DecimalMin("0") @DecimalMax("10") Double radioDespachoKm,
        @NotNull(message = "Escribe el costo de despacho") @Min(value = 0, message = "El despacho no puede costar menos de $0")
        @Max(value = 20000, message = "El despacho puede costar hasta $20.000") Integer costoDespacho,
        @NotNull @Size(max = 7) List<@Valid HorarioForm> horarios) {

    /** Un día con su hora de abrir y cerrar (HH:MM). Día: 0 domingo ... 6 sábado. */
    public record HorarioForm(
            @NotNull @Min(0) @Max(6) Integer dia,
            @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Hora no válida") String abre,
            @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Hora no válida") String cierra) {}

    /** Historia sin etiquetas HTML ni espacios de más (vacía pasa a null). */
    public String historiaLimpia() {
        if (historia == null) return null;
        String h = historia.replaceAll("<[^>]*>", "").strip();
        return h.isEmpty() ? null : h;
    }
}
