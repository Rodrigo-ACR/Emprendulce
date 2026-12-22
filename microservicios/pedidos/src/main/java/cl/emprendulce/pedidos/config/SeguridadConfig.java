package cl.emprendulce.pedidos.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SeguridadConfig {

    /**
     * Todo pide token de Firebase, menos:
     * - el health,
     * - el retorno de Webpay: ahí llega el navegador de la clienta enviado por Transbank, sin token.
     *   Por eso ese retorno no confía en nada de lo que llega: confirma el pago preguntándole a Transbank.
     */
    @Bean
    SecurityFilterChain cadena(HttpSecurity http) throws Exception {
        http
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .requestMatchers("/pagos/webpay/retorno").permitAll()
                .requestMatchers("/pedidos/**", "/pagos/**").authenticated()
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
