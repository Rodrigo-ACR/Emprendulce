package cl.emprendulce.bff;

import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.header.ReferrerPolicyServerHttpHeadersWriter.ReferrerPolicy;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import reactor.core.publisher.Mono;

/**
 * Primera barrera: el BFF revisa el token de Firebase antes de dejar pasar.
 * Cada microservicio lo vuelve a revisar (defensa en profundidad).
 */
@Configuration
@EnableWebFluxSecurity
public class SeguridadConfig {

    /** Rutas que se pueden ver sin iniciar sesión (el catálogo público, las fotos públicas y la portada del BFF). */
    private static final String[] PUBLICAS_GET = {
        "/actuator/health",
        "/api/catalogo/categorias",
        "/api/catalogo/alergenos",
        "/api/catalogo/productos",
        "/api/catalogo/productos/*",
        "/api/catalogo/productos/*/*",      // más de la pastelería y productos similares
        "/api/catalogo/packs",
        "/api/pastelerias",
        "/api/pastelerias/*",
        "/api/pastelerias/*/productos/*",   // detalle de producto por su dirección legible
        "/api/archivos/productos/**",
        "/api/archivos/pastelerias/**",
        "/api/archivos/sitio/**",           // imagen del banner de la portada
        "/api/bff/inicio",
    };

    @Bean
    /**
    * Reglas: OPTIONS libre (lo usa el navegador para CORS), lecturas públicas libres,
    * todo /api con token de Firebase y cualquier otra ruta rechazada.
    * Además agrega cabeceras de seguridad a cada respuesta.
    */
    SecurityWebFilterChain cadena(ServerHttpSecurity http) {
        return http
            .csrf(c -> c.disable())          // API con token en la cabecera, sin sesión
            .cors(Customizer.withDefaults())
            .authorizeExchange(a -> a
                .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .pathMatchers(HttpMethod.GET, PUBLICAS_GET).permitAll()
                // Retorno de Webpay: llega el navegador de la clienta enviado por Transbank, sin token.
                // El microservicio de Pedidos no confía en lo que llega: confirma el pago con Transbank.
                .pathMatchers("/api/pagos/webpay/retorno").permitAll()
                .pathMatchers("/api/**").authenticated()
                .anyExchange().denyAll())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))
            .headers(h -> h
                .contentTypeOptions(Customizer.withDefaults())
                .frameOptions(f -> f.mode(org.springframework.security.web.server.header.XFrameOptionsServerHttpHeadersWriter.Mode.DENY))
                .referrerPolicy(r -> r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)))
            .build();
    }

    @Bean
    /** CORS: qué sitios pueden llamar a la API desde el navegador, con qué métodos y cabeceras. */
    UrlBasedCorsConfigurationSource corsConfigurationSource(@Value("${emprendulce.origenes}") List<String> origenes) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOrigins(origenes);
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        c.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        c.setAllowCredentials(true);
        c.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/api/**", c);
        return fuente;
    }

    /** Llave del límite de peticiones: la IP de quien llama. */
    @Bean
    KeyResolver porIp() {
        return ex -> Mono.just(Optional.ofNullable(ex.getRequest().getRemoteAddress())
                .map(a -> a.getHostString())
                .orElse("desconocida"));
    }
}
