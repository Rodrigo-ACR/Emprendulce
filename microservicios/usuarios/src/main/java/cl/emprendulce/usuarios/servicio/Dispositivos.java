package cl.emprendulce.usuarios.servicio;

import cl.emprendulce.usuarios.config.PropiedadesDosPasos;
import cl.emprendulce.usuarios.dominio.SesionDispositivo;
import cl.emprendulce.usuarios.repositorio.SesionDispositivoRepositorio;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Confiar en este dispositivo por 30 días": se entrega una cookie con 32 bytes al azar
 * y en la base se guarda solo su hash. Sin la cookie, el dispositivo vuelve a pedir código.
 */
@Service
public class Dispositivos {

    private static final SecureRandom AZAR = new SecureRandom();
    private final SesionDispositivoRepositorio repo;
    private final PropiedadesDosPasos p;

    public Dispositivos(SesionDispositivoRepositorio repo, PropiedadesDosPasos p) {
        this.repo = repo;
        this.p = p;
    }

    @Transactional
    /**
    * Revisa si la cookie que trae el navegador es de un dispositivo de confianza vigente.
    * Compara el hash de la cookie (nunca la cookie misma) y, si calza, anota el uso.
    */
    public boolean esConfiable(UUID usuarioId, String cookie) {
        if (cookie == null || cookie.length() > 100) return false;
        return repo.findFirstByUsuarioIdAndHuellaHashAndCerradaEnIsNullAndConfiableHastaAfter(
                        usuarioId, sha256(cookie), OffsetDateTime.now())
                .map(s -> { s.usar(); return true; })
                .orElse(false);
    }

    /** Guarda el dispositivo y devuelve el valor de la cookie. */
    @Transactional
    public String confiar(UUID usuarioId, String agente) {
        byte[] b = new byte[32];
        AZAR.nextBytes(b);
        String cookie = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        String nombre = describir(agente);
        repo.save(new SesionDispositivo(usuarioId, nombre, sha256(cookie),
                OffsetDateTime.now().plus(p.dispositivoConfiable())));
        return cookie;
    }

    @Transactional
    /** Le quita la confianza a todos los dispositivos de la persona y dice cuántos eran. */
    public int cerrarTodos(UUID usuarioId) {
        var abiertas = repo.findByUsuarioIdAndCerradaEnIsNull(usuarioId);
        abiertas.forEach(SesionDispositivo::cerrar);
        return abiertas.size();
    }

    /** "Chrome en Windows" a partir del User-Agent, sin guardarlo completo. */
    static String describir(String a) {
        if (a == null) return "Dispositivo desconocido";
        String nav = a.contains("Edg/") ? "Edge" : a.contains("Chrome/") ? "Chrome" : a.contains("Firefox/") ? "Firefox"
                : a.contains("Safari/") ? "Safari" : "Navegador";
        String so = a.contains("Android") ? "Android" : a.contains("iPhone") ? "iPhone" : a.contains("Windows") ? "Windows"
                : a.contains("Mac OS") ? "Mac" : a.contains("Linux") ? "Linux" : "otro sistema";
        return nav + " en " + so;
    }

    static String sha256(String t) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(t.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
