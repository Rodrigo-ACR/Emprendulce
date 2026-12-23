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
        @NotNull @Size(max = 7) List<@Valid HorarioForm> horarios,
        // Contacto público (opcional). Instagram sin @; WhatsApp chileno (+56 9 ...), se deja como +569XXXXXXXX
        @Size(max = 100, message = "El Instagram es muy largo") String instagram,
        @Size(max = 20, message = "El WhatsApp no es válido") String whatsapp,
        // Pausar la tienda: no recibe pedidos; el mensaje se muestra en su página
        Boolean pausada,
        @Size(max = 120, message = "El mensaje puede tener hasta 120 letras") String mensajePausa) {

    /** Un día con su hora de abrir y cerrar (HH:MM). Día: 0 domingo ... 6 sábado. */
    public record HorarioForm(
            @NotNull @Min(0) @Max(6) Integer dia,
            @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Hora no válida") String abre,
            @NotNull @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$", message = "Hora no válida") String cierra) {}

    /** Instagram limpio: sin @ ni espacios; vacío pasa a null. Devuelve "" si tiene letras no permitidas. */
    public String instagramLimpio() {
        if (instagram == null || instagram.isBlank()) return null;
        String i = instagram.strip().replaceFirst("^@", "").replaceFirst("^(https?://)?(www\\.)?instagram\\.com/", "").replaceAll("/+$", "");
        return i.matches("^[A-Za-z0-9._]{1,30}$") ? i : "";
    }

    /** WhatsApp como +569XXXXXXXX (acepta espacios, guiones y sin +56); vacío pasa a null; "" si no es válido. */
    public String whatsappLimpio() {
        if (whatsapp == null || whatsapp.isBlank()) return null;
        String d = whatsapp.replaceAll("[\\s\\-()]", "");
        if (d.matches("^9\\d{8}$")) d = "+56" + d;
        else if (d.matches("^569\\d{8}$")) d = "+" + d;
        return d.matches("^\\+569\\d{8}$") ? d : "";
    }

    /** Mensaje de pausa sin etiquetas HTML ni espacios de más (vacío pasa a null). */
    public String mensajePausaLimpio() {
        if (mensajePausa == null) return null;
        String m = mensajePausa.replaceAll("<[^>]*>", "").strip();
        return m.isEmpty() ? null : m;
    }

    /** Historia sin etiquetas HTML ni espacios de más (vacía pasa a null). */
    public String historiaLimpia() {
        if (historia == null) return null;
        String h = historia.replaceAll("<[^>]*>", "").strip();
        return h.isEmpty() ? null : h;
    }
}
