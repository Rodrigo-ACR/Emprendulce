package cl.emprendulce.usuarios.servicio;

import cl.emprendulce.usuarios.dominio.Usuario;
import cl.emprendulce.usuarios.repositorio.UsuarioRepositorio;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registro, inicio de sesión y verificación en dos pasos. */
@Service
public class Sesiones {

    private final UsuarioRepositorio usuarios;
    private final CodigoDosPasos codigos;
    private final Dispositivos dispositivos;
    private final Eventos eventos;

    public Sesiones(UsuarioRepositorio usuarios, CodigoDosPasos codigos, Dispositivos dispositivos, Eventos eventos, Personas personas) {
        this.personas = personas;
        this.usuarios = usuarios;
        this.codigos = codigos;
        this.dispositivos = dispositivos;
        this.eventos = eventos;
    }

    /** Respuesta del inicio de sesión: si pide código, a qué correo (oculto) o la persona ya verificada. */
    private final Personas personas;

    public record ResultadoSesion(boolean pideCodigo, String correoOculto, Usuario usuario) {}

    /** Busca a la persona del token. Si no tiene perfil todavía, responde 404 "Completa tu registro". */
    public Usuario buscar(Jwt token) {
        return usuarios.findByFirebaseUidAndEliminadoEnIsNull(token.getSubject())
                .orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "Completa tu registro para continuar."));
    }

    /**
     * true si este ingreso ya pasó por Usuarios como corresponde a la cuenta:
     * si la cuenta pide código (pastelería, admin o dos pasos activados), tiene que haberlo puesto.
     */
    public boolean verificada(Jwt token) {
        String nivel = codigos.nivel(token.getSubject(), token.getClaim("auth_time"));
        if (nivel == null) return false;
        if (CodigoDosPasos.pasoSegundoPaso(nivel)) return true;
        return usuarios.findByFirebaseUidAndEliminadoEnIsNull(token.getSubject())
                .map(u -> !(u.isDosPasosActiva() || u.dosPasosObligatoria()))
                .orElse(true);   // sin perfil todavía: la ruta misma responderá "Completa tu registro"
    }

    /** Solo crea clientas. Las pastelerías nacen de una postulación aprobada. */
    @Transactional
    public Usuario registrar(Jwt token, String nombre, String telefono, boolean aceptaOfertas) {
        // 1. No deja registrar dos veces la misma cuenta de Firebase ni el mismo correo.
        if (usuarios.findByFirebaseUidAndEliminadoEnIsNull(token.getSubject()).isPresent()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Esta cuenta ya está registrada.");
        }
        String correo = token.getClaimAsString("email");
        if (correo == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La cuenta no tiene correo.");
        // Esta parte exige que el correo esté comprobado: Firebase lo marca en email_verified
        // recién cuando la persona abre el enlace que le llegó. Así nadie se registra con el correo de otra.
        if (!Boolean.TRUE.equals(token.getClaimAsBoolean("email_verified"))) {
            throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Primero confirma tu correo con el enlace que te mandamos.");
        }
        if (usuarios.existeCorreo(correo)) throw new ErrorNegocio(HttpStatus.CONFLICT, "Ese correo ya tiene una cuenta.");

        // 2. Guarda el perfil. El correo sale del token (ya comprobado con email_verified), no de lo que manda la web.
        Usuario u = new Usuario(token.getSubject(), nombre.strip(), correo);
        u.setTelefono(telefono);
        u.setAceptaOfertas(aceptaOfertas);
        try {
            u = usuarios.saveAndFlush(u);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // Dos registros al mismo tiempo con el mismo correo: la base de datos frena el segundo
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Ese correo ya tiene una cuenta.");
        }
        eventos.publicar("USUARIO_REGISTRADO", u.getId().toString(), Map.of("correo", correo, "nombre", u.getNombre()));
        return u;
    }

    /** Después de la contraseña: decide si hace falta el código. */
    public ResultadoSesion iniciar(Jwt token, String cookieDispositivo, String agente) {
        Usuario u = buscar(token);
        String id = u.getId().toString();

        // 1. Si no tiene los dos pasos, o el dispositivo es de confianza, entra directo.
        boolean pide = u.isDosPasosActiva() || u.dosPasosObligatoria();
        if (!pide) {
            codigos.marcarVerificada(token.getSubject(), token.getClaim("auth_time"), CodigoDosPasos.DIRECTO);
            personas.publicar(u);   // los demás servicios ya saben quién es
            return new ResultadoSesion(false, null, u);
        }
        if (dispositivos.esConfiable(u.getId(), cookieDispositivo)) {
            codigos.marcarVerificada(token.getSubject(), token.getClaim("auth_time"), CodigoDosPasos.DISPOSITIVO);
            personas.publicar(u);
            return new ResultadoSesion(false, null, u);
        }

        // 2. Si este mismo ingreso ya había pasado el código (por ejemplo, recargó la página), no lo pide otra vez.
        //    Ojo: una marca "directo" (de cuando era clienta sin dos pasos) NO cuenta: ahí sí pide el código.
        if (CodigoDosPasos.pasoSegundoPaso(codigos.nivel(token.getSubject(), token.getClaim("auth_time")))) {
            personas.publicar(u);
            return new ResultadoSesion(false, null, u);
        }

        // 3. Genera el código y avisa a Notificaciones por Kafka para que mande el correo 02.
        String codigo = codigos.generar(id);
        eventos.publicar("CODIGO_SOLICITADO", id, Map.of(
                "correo", u.getCorreo(), "nombre", u.getNombre(), "codigo", codigo,
                "dispositivo", Dispositivos.describir(agente)));
        return new ResultadoSesion(true, ocultar(u.getCorreo()), null);
    }

    /** Genera un código nuevo y lo vuelve a mandar (con la espera de 30 s y el máximo de 5 por hora). */
    public void reenviar(Jwt token, String agente) {
        Usuario u = buscar(token);
        String codigo = codigos.generar(u.getId().toString());
        eventos.publicar("CODIGO_SOLICITADO", u.getId().toString(), Map.of(
                "correo", u.getCorreo(), "nombre", u.getNombre(), "codigo", codigo,
                "dispositivo", Dispositivos.describir(agente)));
    }

    /** Devuelve la cookie del dispositivo si pidió confiar en él, o null. */
    public String verificar(Jwt token, String codigo, boolean confiar, String agente) {
        Usuario u = buscar(token);
        String id = u.getId().toString();
        // 1. Revisa el código. Si falla, deja registro del intento malo o del bloqueo.
        try {
            codigos.verificar(id, codigo);
        } catch (ErrorNegocio e) {
            eventos.publicar(codigos.estaBloqueado(id) ? "BLOQUEO_15_MIN" : "CODIGO_FALLIDO", id, Map.of());
            throw e;
        }
        // 2. Calzó: marca el ingreso como verificado y avisa (correo 03, nuevo inicio de sesión).
        // 3. Si marcó "Confiar 30 días", guarda el dispositivo y devuelve la cookie.
        codigos.marcarVerificada(token.getSubject(), token.getClaim("auth_time"), CodigoDosPasos.CON_CODIGO);
        personas.publicar(u);
        eventos.publicar("DISPOSITIVO_NUEVO", id, Map.of(
                "correo", u.getCorreo(), "nombre", u.getNombre(), "dispositivo", Dispositivos.describir(agente)));
        return confiar ? dispositivos.confiar(u.getId(), agente) : null;
    }

    @Transactional
    /** Activa o apaga los dos pasos. Una pastelería o el admin no pueden apagarlos. */
    public Usuario cambiarDosPasos(Jwt token, boolean activa) {
        Usuario u = buscar(token);
        if (!activa && u.dosPasosObligatoria()) {
            throw new ErrorNegocio(HttpStatus.FORBIDDEN, "En las pastelerías la verificación en dos pasos es obligatoria.");
        }
        u.setDosPasosActiva(activa);
        eventos.publicar(activa ? "DOS_PASOS_ACTIVADA" : "DOS_PASOS_DESACTIVADA", u.getId().toString(),
                Map.of("correo", u.getCorreo(), "nombre", u.getNombre()));
        return u;
    }

    /**
     * Cerrar las otras sesiones:
     * esta parte quita la confianza a todos los dispositivos (piden código otra vez)
     * y en esta parte corta al tiro los demás ingresos abiertos (sus tokens dejan de servir en el BFF).
     * Devuelve cuántos ingresos abiertos cortó.
     */
    public int cerrarOtrasSesiones(Jwt token) {
        Usuario u = buscar(token);
        dispositivos.cerrarTodos(u.getId());
        int n = codigos.cerrarOtrosIngresos(token.getSubject(), token.getClaim("auth_time"));
        eventos.publicar("SESIONES_CERRADAS", u.getId().toString(), Map.of());
        return n;
    }

    /** camila@gmail.com -> ca****@gmail.com */
    static String ocultar(String correo) {
        int arroba = correo.indexOf('@');
        if (arroba < 1) return "****";
        return correo.substring(0, Math.min(2, arroba)) + "****" + correo.substring(arroba);
    }
}
