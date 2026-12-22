package cl.emprendulce.usuarios.web;

import cl.emprendulce.usuarios.dominio.Usuario;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;

/** Lo que entra y sale por la API. Nunca se devuelve la entidad completa. */
public final class Dtos {
    private Dtos() {}

    public record Registro(
            @NotBlank @Size(max = 80) @Pattern(regexp = "^[^<>]*$", message = "El nombre no puede tener < ni >") String nombre,
            @Pattern(regexp = "^\\+?[0-9]{8,14}$", message = "Teléfono no válido") String telefono,
            Boolean aceptaOfertas) {
        public boolean ofertas() { return Boolean.TRUE.equals(aceptaOfertas); }
    }

    public record Verificar(@NotBlank @Pattern(regexp = "^\\d{6}$", message = "El código son 6 números") String codigo,
                            Boolean confiarDispositivo) {
        public boolean confiar() { return Boolean.TRUE.equals(confiarDispositivo); }
    }

    public record CambiarDosPasos(@jakarta.validation.constraints.NotNull Boolean activa) {}

    public record UsuarioVista(String id, String nombre, String rol, Map<String, Object> avatar,
                               boolean dosPasosActiva, boolean verificado) {
        public static UsuarioVista de(Usuario u, boolean verificado) {
            return new UsuarioVista(u.getId().toString(), u.getNombre(), u.getRol().name(), u.getAvatar(),
                    u.isDosPasosActiva(), verificado);
        }
    }

    public record RespuestaSesion(boolean pideCodigo, String correoOculto, UsuarioVista usuario) {}

    public record RespuestaVerificar(UsuarioVista usuario) {}

    public record Error(String mensaje) {}
}
