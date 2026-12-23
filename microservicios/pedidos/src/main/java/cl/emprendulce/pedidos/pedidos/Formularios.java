package cl.emprendulce.pedidos.pedidos;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Lo que manda la web para crear un pedido. Los precios NO vienen: se sacan de la base. */
public final class Formularios {
    private Formularios() {}

    public record Item(
            @NotNull UUID tamanoId,
            @Min(value = 1, message = "La cantidad mínima es 1") @Max(value = 20, message = "Máximo 20 unidades por producto") int cantidad,
            @Size(max = 60, message = "El texto de la torta puede tener hasta 60 letras") String textoTorta) {}

    public record DireccionNueva(
            @NotBlank(message = "Falta la calle") @Size(max = 100) String calle,
            @NotBlank(message = "Falta el número") @Size(max = 10) String numero,
            @Size(max = 20) String depto,
            @NotBlank(message = "Falta la comuna") @Size(max = 50) String comuna,
            @Size(max = 160) String referencia) {}

    public record NuevoPedido(
            @NotEmpty(message = "El carrito está vacío") @Size(max = 20) List<@Valid Item> items,
            @NotNull @Pattern(regexp = "retiro|despacho", message = "Elige retiro o despacho") String tipoEntrega,
            UUID direccionId,
            @Valid DireccionNueva direccionNueva,
            @NotNull(message = "Elige cuándo lo quieres") OffsetDateTime entrega,
            @Size(max = 300) String nota,
            @Size(max = 120) String alergia) {}

    /** Cambio de estado. motivo: obligatorio al rechazar (lo ve la clienta), hasta 200 letras. */
    public record CambioEstado(@NotBlank String estado,
                               @Size(max = 200, message = "El motivo puede tener hasta 200 letras") String motivo) {}

    /** Reseña de la clienta: estrellas 1 a 5, texto opcional (hasta 600) y el producto del pedido que reseña (opcional). */
    public record NuevaResena(
            @NotNull(message = "Elige de 1 a 5 estrellas") @Min(value = 1, message = "Elige de 1 a 5 estrellas") @Max(value = 5, message = "Elige de 1 a 5 estrellas") Integer estrellas,
            @Size(max = 600, message = "La opinión puede tener hasta 600 letras") String texto,
            UUID productoId) {}

    /** Tiempo que la pastelería se da para aceptar pedidos (solo los valores permitidos). */
    public record Ajustes(@NotNull(message = "Elige un tiempo") Integer minutosAceptar) {}
}
