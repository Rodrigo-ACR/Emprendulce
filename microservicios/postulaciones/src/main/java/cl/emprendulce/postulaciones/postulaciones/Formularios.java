package cl.emprendulce.postulaciones.postulaciones;

import jakarta.validation.constraints.*;
import java.util.List;

/** Lo que mandan el formulario "Postula tu pastelería" y el admin al decidir, con sus reglas. */
public final class Formularios {
    private Formularios() {}

    public record NuevaPostulacion(
            @NotBlank(message = "Escribe el nombre de tu pastelería") @Size(min = 3, max = 80, message = "El nombre debe tener entre 3 y 80 letras")
            @Pattern(regexp = "^[^<>]*$", message = "El nombre no puede tener < ni >") String nombrePasteleria,
            @NotBlank(message = "Escribe el RUT") String rut,
            @NotBlank(message = "Escribe tu teléfono") @Pattern(regexp = "^\\+?56?\\s?9[\\s\\d]{8,10}$", message = "Escribe un celular chileno, por ejemplo +56 9 1234 5678") String telefono,
            @NotBlank(message = "Escribe la dirección") @Size(min = 5, max = 160) @Pattern(regexp = "^[^<>]*$", message = "La dirección no puede tener < ni >") String direccion,
            @NotBlank(message = "Escribe la comuna") @Size(min = 2, max = 50) @Pattern(regexp = "^[^<>]*$", message = "La comuna no puede tener < ni >") String comuna,
            @Size(max = 1000, message = "Cuéntanos en hasta 1000 letras") String descripcion,
            @NotNull @Size(min = 1, max = 5, message = "Sube entre 1 y 5 fotos de tus productos") List<String> fotos,
            @NotBlank(message = "Sube tu resolución sanitaria") String resolucion,
            String fotoLocal) {

        /** Teléfono solo con números y el +56 adelante: "+56 9 1234 5678" -> "+56912345678". */
        public String telefonoLimpio() {
            String n = telefono.replaceAll("\\D", "");
            if (n.startsWith("56")) n = n.substring(2);
            return "+56" + n;
        }

        /** Descripción sin etiquetas HTML ni espacios de más (vacía pasa a null). */
        public String descripcionLimpia() {
            if (descripcion == null) return null;
            String d = descripcion.replaceAll("<[^>]*>", "").strip();
            return d.isEmpty() ? null : d;
        }
    }

    /**
     * Decisión del admin.
     * aprobar=true: se crea la pastelería. producto (opcional) va en el correo: "Tu ___ nos conquistó".
     * aprobar=false: se rechaza y el motivo es obligatorio (le llega por correo).
     */
    public record Decision(@NotNull(message = "Elige aprobar o rechazar") Boolean aprobar,
                           @Size(max = 500) String motivo,
                           @Size(max = 60) @Pattern(regexp = "^[^<>]*$") String producto) {}
}
