package cl.emprendulce.usuarios.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Toda petición trae el token de Firebase (Authorization: Bearer ...).
 * Spring revisa la firma con las llaves públicas de Google, que el emisor sea
 * nuestro proyecto y que no esté vencido. Sin token válido: 401.
 */
@Configuration
public class SeguridadConfig {

    @Bean
    /**
    * Reglas de seguridad: sin sesión guardada en el servidor, el health es público
    * y todo lo demás pide un token de Firebase válido.
    */
    SecurityFilterChain cadena(HttpSecurity http) throws Exception {
        http
            .csrf(c -> c.disable())                 // API sin cookies de sesión: CSRF no aplica
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
