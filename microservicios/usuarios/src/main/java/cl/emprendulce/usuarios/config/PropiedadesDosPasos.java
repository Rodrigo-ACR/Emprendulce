package cl.emprendulce.usuarios.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Reglas de la verificación en dos pasos (ver application.yml). */
@ConfigurationProperties(prefix = "emprendulce.dos-pasos")
public record PropiedadesDosPasos(
        String secreto,
        Duration duracionCodigo,
        int intentos,
        Duration bloqueo,
        Duration esperaReenvio,
        int enviosPorHora,
        Duration sesionVerificada,
        Duration dispositivoConfiable) {

    public PropiedadesDosPasos {
        if (secreto == null || secreto.length() < 32) {
            throw new IllegalStateException("CODIGO_SECRETO debe tener al menos 32 caracteres");
        }
    }
}
