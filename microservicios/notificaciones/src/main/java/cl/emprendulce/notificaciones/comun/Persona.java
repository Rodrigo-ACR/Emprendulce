package cl.emprendulce.notificaciones.comun;

import java.util.UUID;

/**
 * Quién está haciendo la petición, ya buscado en la base:
 * su id, nombre, correo, rol y (si es pastelería) el id de su pastelería.
 */
public record Persona(UUID id, String nombre, String correo, String rol, UUID pasteleriaId) {
    public static final String ATRIBUTO = "persona";

    public boolean esPasteleria() { return "pasteleria".equals(rol) && pasteleriaId != null; }

    public boolean esAdmin() { return "admin".equals(rol); }
}
