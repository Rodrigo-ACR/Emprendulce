package cl.emprendulce.catalogo.panel;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;

/** Lo que manda el formulario de productos del panel, con sus reglas. */
public final class Formularios {
    private Formularios() {}

    public record TamanoForm(
            UUID id,   // vacío = tamaño nuevo
            @NotBlank(message = "Cada tamaño necesita un nombre") @Size(max = 40) @Pattern(regexp = "^[^<>]*$", message = "El tamaño no puede tener < ni >") String nombre,
            @Min(value = 1, message = "Las porciones deben ser 1 o más") @Max(500) Integer porciones,
            @NotNull(message = "Cada tamaño necesita precio") @Min(value = 500, message = "El precio mínimo es $500") @Max(value = 1000000, message = "El precio máximo es $1.000.000") Integer precio) {}

    public record ProductoForm(
            @NotBlank(message = "El producto necesita un nombre") @Size(min = 2, max = 80, message = "El nombre debe tener entre 2 y 80 letras")
            @Pattern(regexp = "^[^<>]*$", message = "El nombre no puede tener < ni >") String nombre,
            @Size(max = 1000, message = "La descripción puede tener hasta 1000 letras") String descripcion,
            @NotNull(message = "Elige una categoría") Integer categoriaId,
            Boolean esVegano,
            Boolean sinGluten,
            Boolean personalizable,
            @Min(0) @Max(30) Integer diasAnticipo,
            @NotEmpty(message = "Agrega al menos un tamaño con su precio") @Size(max = 6, message = "Máximo 6 tamaños") List<@Valid TamanoForm> tamanos,
            @Size(max = 6) List<Integer> alergenos) {

        public boolean vegano() { return Boolean.TRUE.equals(esVegano); }
        public boolean gluten() { return Boolean.TRUE.equals(sinGluten); }
        public boolean personal() { return Boolean.TRUE.equals(personalizable); }
        public int anticipo() { return diasAnticipo == null ? 0 : diasAnticipo; }
        public List<Integer> listaAlergenos() { return alergenos == null ? List.of() : alergenos.stream().distinct().toList(); }
        /** Descripción sin etiquetas HTML ni espacios de más. */
        public String descripcionLimpia() {
            return descripcion == null ? null : descripcion.replaceAll("<[^>]*>", "").strip();
        }
    }

    public record CambiarVisible(@NotNull Boolean visible) {}
}
