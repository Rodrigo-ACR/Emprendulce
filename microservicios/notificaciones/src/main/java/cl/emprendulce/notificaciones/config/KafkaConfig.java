package cl.emprendulce.notificaciones.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaConfig {

    /**
     * Si un evento falla (por ejemplo, Brevo no responde), lo reintenta 3 veces con 2 segundos
     * entre cada intento. Después lo deja pasar para no trabar la cola (el error queda en el log y en MongoDB).
     */
    @Bean
    DefaultErrorHandler reintentosKafka() {
        return new DefaultErrorHandler(new FixedBackOff(2000L, 3L));
    }
}
