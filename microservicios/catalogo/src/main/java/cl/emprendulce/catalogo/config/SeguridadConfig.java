package cl.emprendulce.catalogo.config;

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
     * Reglas: mirar el catálogo es libre (sin cuenta); el panel de la pastelería pide token de Firebase.
     * Que sea pastelería y que haya pasado los dos pasos lo revisa FiltroPanel.
     */
    @Bean
    SecurityFilterChain cadena(HttpSecurity http) throws Exception {
        http
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/catalogo/panel/**").authenticated()
                .requestMatchers("/catalogo/favoritos", "/catalogo/favoritos/**").authenticated()   // antes que el GET público
                .requestMatchers(HttpMethod.GET, "/catalogo/**", "/pastelerias/**", "/actuator/health").permitAll()
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
