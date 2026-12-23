package cl.emprendulce.archivos.config;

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
     * Esta parte dice quién puede entrar:
     * - Ver una foto (GET) es público: aparecen en el catálogo para cualquiera.
     * - Subir o borrar pide token de Firebase (y después FiltroSesion revisa que sea una pastelería).
     * - Los archivos de postulación se suben con cualquier cuenta y solo el admin los ve.
     * - Todo lo demás se niega.
     */
    @Bean
    SecurityFilterChain cadena(HttpSecurity http) throws Exception {
        http
            .csrf(c -> c.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.GET, "/archivos/productos/*/*", "/archivos/pastelerias/*/*").permitAll()
                // Imagen del banner de la portada: verla es público, cambiarla es del admin
                .requestMatchers(HttpMethod.GET, "/archivos/sitio/portada", "/archivos/sitio/portada/*",
                                 "/archivos/sitio/banners", "/archivos/sitio/banners/*").permitAll()
                // Banners de la portada (admin): crear, cambiar, ordenar, subir imagen y borrar
                .requestMatchers(HttpMethod.POST, "/archivos/admin/banners").authenticated()
                .requestMatchers(HttpMethod.PUT, "/archivos/admin/banners/**").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/archivos/admin/banners/*").authenticated()
                .requestMatchers(HttpMethod.PUT, "/archivos/panel/**", "/archivos/postulacion/*", "/archivos/admin/portada", "/archivos/admin/portada/ajuste").authenticated()
                .requestMatchers(HttpMethod.GET, "/archivos/admin/**", "/archivos/panel/productos/*/fotos").authenticated()
                // Galería del producto: agregar una foto y elegir la principal
                .requestMatchers(HttpMethod.POST, "/archivos/panel/productos/*/fotos", "/archivos/panel/productos/*/fotos/*/principal").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/archivos/panel/**", "/archivos/admin/portada").authenticated()
                .anyRequest().denyAll())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()));
        return http.build();
    }
}
