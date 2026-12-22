package cl.emprendulce.bff.agregados;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Límite de peticiones para las rutas propias del BFF (/api/bff/...).
 * Las rutas que se reenvían a los microservicios ya tienen el límite del BFF; estas no pasan por ahí,
 * así que se cuentan aquí: máximo 20 por segundo por IP, con un contador en Redis que se borra solo.
 * Detrás de Caddy, la IP real llega en X-Forwarded-For (ver server.forward-headers-strategy).
 */
@Component
public class LimiteAgregados implements WebFilter {

    static final int POR_SEGUNDO = 20;
    private final ReactiveStringRedisTemplate redis;

    public LimiteAgregados(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange ex, WebFilterChain cadena) {
        if (!ex.getRequest().getPath().value().startsWith("/api/bff/")) return cadena.filter(ex);
        String ip = Optional.ofNullable(ex.getRequest().getRemoteAddress()).map(a -> a.getHostString()).orElse("desconocida");
        String clave = "ed:bff:limite:" + ip + ":" + Instant.now().getEpochSecond();
        return redis.opsForValue().increment(clave)
                .flatMap(n -> n == 1 ? redis.expire(clave, Duration.ofSeconds(2)).thenReturn(n) : Mono.just(n))
                .onErrorReturn(0L)   // si Redis falla, no se bloquea a nadie
                .flatMap(n -> {
                    if (n <= POR_SEGUNDO) return cadena.filter(ex);
                    ex.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
                    ex.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
                    var cuerpo = ex.getResponse().bufferFactory().wrap("{\"mensaje\":\"Vas muy rápido. Espera un momento.\"}".getBytes());
                    return ex.getResponse().writeWith(Mono.just(cuerpo));
                });
    }
}
