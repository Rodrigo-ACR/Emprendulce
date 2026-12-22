package cl.emprendulce.bff;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusReactiveJwtDecoder;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import reactor.core.publisher.Mono;

/**
 * Cómo revisa el BFF el token de Firebase.
 * 1. Firma con las llaves públicas de Google, emisor (iss) y vencimiento.
 * 2. Que el token sea para este proyecto (aud = id del proyecto de Firebase).
 * 3. Que ese ingreso no esté cerrado: al apretar Salir, Usuarios anota "ed:salida:<uid>:<auth_time>"
 *    en Redis, y desde ahí ningún token de ese ingreso pasa, aunque Firebase lo haya renovado.
 */
@Configuration
public class DecodificadorToken {

    @Bean
    ReactiveJwtDecoder decodificador(
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String llaves,
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String emisor,
            @Value("${FIREBASE_PROJECT_ID}") String proyecto,
            ReactiveStringRedisTemplate redis) {

        // Esta parte arma el revisor de firma, emisor y vencimiento
        NimbusReactiveJwtDecoder base = NimbusReactiveJwtDecoder.withJwkSetUri(llaves).build();

        // En esta parte se suma la revisión de audiencia: el token tiene que ser de nuestro proyecto
        base.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(emisor),
                (Jwt jwt) -> jwt.getAudience() != null && jwt.getAudience().contains(proyecto)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "El token no es de este proyecto", null))));

        // Esta parte revisa en Redis si el ingreso se cerró. Si Redis no responde, se deja pasar
        // (los microservicios igual revisan el token), para no botar a todos por una caída.
        return token -> base.decode(token).flatMap(jwt ->
                redis.hasKey("ed:salida:" + jwt.getSubject() + ":" + jwt.getClaims().get("auth_time"))
                        .onErrorReturn(false)
                        .flatMap(cerrado -> cerrado
                                ? Mono.error(new BadJwtException("Este ingreso ya se cerró. Vuelve a ingresar."))
                                : Mono.just(jwt)));
    }
}
