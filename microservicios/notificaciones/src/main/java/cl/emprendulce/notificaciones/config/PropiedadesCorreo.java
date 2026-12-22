package cl.emprendulce.notificaciones.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Datos para mandar correos (ver application.yml).
 * Si brevoApiKey viene vacía, el servicio trabaja en modo prueba.
 */
@ConfigurationProperties(prefix = "emprendulce.correo")
public record PropiedadesCorreo(
        String brevoApiKey,
        String remitenteCorreo,
        String remitenteNombre,
        String urlWeb,
        String urlImagenes,
        String carpetaPrueba) {

    /** true cuando no hay llave de Brevo: los correos se guardan como archivos en vez de enviarse. */
    public boolean modoPrueba() {
        return brevoApiKey == null || brevoApiKey.isBlank();
    }
}
