package cl.emprendulce.usuarios.datos;

import cl.emprendulce.usuarios.dominio.Usuario;
import cl.emprendulce.usuarios.repositorio.UsuarioRepositorio;
import cl.emprendulce.usuarios.servicio.ErrorNegocio;
import cl.emprendulce.usuarios.servicio.Personas;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Mis datos" de la cuenta: nombre, RUT, celular y correo, y las direcciones guardadas.
 * Todo se busca SIEMPRE con el id de la persona que llama (sale de su sesión), nunca con un id que mande la web:
 * así nadie puede ver ni cambiar los datos o direcciones de otra cuenta.
 */
@Service
public class MisDatos {

    /** Cuántas direcciones puede tener guardadas una persona. */
    static final int MAXIMO_DIRECCIONES = 5;

    private final UsuarioRepositorio usuarios;
    private final NamedParameterJdbcTemplate db;
    private final Personas personas;
    private final cl.emprendulce.usuarios.comun.Cifrado cifrado;   // calle, número, depto y referencia van cifrados

    public MisDatos(UsuarioRepositorio usuarios, NamedParameterJdbcTemplate db, Personas personas,
                    cl.emprendulce.usuarios.comun.Cifrado cifrado) {
        this.usuarios = usuarios;
        this.cifrado = cifrado;
        this.db = db;
        this.personas = personas;
    }

    // ---------------------------------------------------------------- Datos personales

    public record Datos(String nombre, String correo, String rut, String celular, String rol, String desde, String avatar,
                        Map<String, String> colores) {}   // colores cambiados del avatar: { "#COLOR_ORIGINAL": "#COLOR_NUEVO" }

    public record CambioDatos(String nombre, String rut, String celular) {}

    /** Mis datos. El correo es el de Firebase (con el que inicia sesión), por eso aquí solo se muestra. */
    public Datos ver(Usuario u) {
        return new Datos(u.getNombre(), u.getCorreo(), u.getRut(), u.getTelefono(), u.getRol().name(),
                u.getCreadoEn() == null ? null : u.getCreadoEn().toLocalDate().toString(), avatarDe(u), coloresDe(u));
    }

    // ---------------------------------------------------------------- Avatar (el ícono del perfil)

    /** Avatares que cualquiera puede elegir: los 20 normales y los 3 especiales (dibujos de assets/svg/svg-avatares). */
    static final java.util.Set<String> AVATARES = java.util.stream.Stream.concat(
            java.util.stream.IntStream.rangeClosed(1, 20).mapToObj(n -> String.format("usuario-%02d", n)),
            java.util.stream.Stream.of("alien", "robot", "heisenberg")).collect(java.util.stream.Collectors.toUnmodifiableSet());
    /** Los de chef son para pastelerías (y el admin); el de admin, solo para el admin. */
    static final java.util.Set<String> DE_CHEF = java.util.Set.of("chef-mujer", "chef-hombre");
    /** Cuántos colores se pueden cambiar como máximo (un avatar tiene menos de 30). */
    static final int MAXIMO_COLORES = 40;
    static final java.util.regex.Pattern HEX = java.util.regex.Pattern.compile("^#[0-9A-F]{6}$");

    /** true si esta cuenta puede usar ese avatar, según su rol. */
    static boolean puedeUsar(Usuario u, String avatar) {
        String rol = u.getRol().name();
        return AVATARES.contains(avatar)
                || (DE_CHEF.contains(avatar) && (rol.equals("pasteleria") || rol.equals("admin")))
                || ("admin".equals(avatar) && rol.equals("admin"));
    }

    /** El avatar guardado de la cuenta (o el de siempre si no tiene). */
    static String avatarDe(Usuario u) {
        Object a = u.getAvatar() == null ? null : u.getAvatar().get("avatar");
        return a instanceof String s && (AVATARES.contains(s) || DE_CHEF.contains(s) || "admin".equals(s)) ? s : "usuario-11";
    }

    /** Los colores cambiados que tiene guardados (solo pares #RRGGBB válidos). */
    @SuppressWarnings("unchecked")
    static Map<String, String> coloresDe(Usuario u) {
        Object c = u.getAvatar() == null ? null : u.getAvatar().get("colores");
        Map<String, String> limpio = new java.util.TreeMap<>();
        if (c instanceof Map<?, ?> m) {
            m.forEach((k, v) -> {
                if (k instanceof String a && v instanceof String b && HEX.matcher(a).matches() && HEX.matcher(b).matches()) limpio.put(a, b);
            });
        }
        return limpio;
    }

    /**
     * Cambia el avatar de la cuenta y sus colores.
     * 1. El avatar tiene que ser de la lista y permitido para su rol (chef: pastelerías; admin: solo el admin).
     * 2. Los colores son pares "#COLOR_ORIGINAL": "#COLOR_NUEVO" (solo #RRGGBB, máximo 40): así en el dibujo
     *    nunca se guarda otra cosa que un color. Si no vienen colores, el avatar queda con sus colores de siempre.
     */
    @Transactional
    public Datos cambiarAvatar(Usuario u, String avatar, Map<String, String> colores) {
        if (avatar == null || !puedeUsar(u, avatar)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige uno de los avatares de la lista.");
        Map<String, String> limpios = new java.util.TreeMap<>();
        if (colores != null) {
            if (colores.size() > MAXIMO_COLORES) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Son demasiados colores.");
            colores.forEach((original, nuevo) -> {
                String a = original == null ? "" : original.toUpperCase(java.util.Locale.ROOT);
                String b = nuevo == null ? "" : nuevo.toUpperCase(java.util.Locale.ROOT);
                if (!HEX.matcher(a).matches() || !HEX.matcher(b).matches()) {
                    throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Los colores tienen que ser como #E8708A.");
                }
                if (!a.equals(b)) limpios.put(a, b);   // un color cambiado por sí mismo no se guarda
            });
        }
        Map<String, Object> nuevo = new java.util.HashMap<>(u.getAvatar() == null ? Map.of() : u.getAvatar());
        nuevo.put("avatar", avatar);
        nuevo.put("colores", limpios);
        u.setAvatar(nuevo);
        usuarios.saveAndFlush(u);
        return ver(u);
    }

    /**
     * Cambia nombre, RUT y celular.
     * 1. Revisa cada dato (el RUT con su dígito verificador, el celular chileno) y los deja ordenados.
     *    RUT y celular son opcionales: si vienen vacíos se borran.
     * 2. Guarda. Si el RUT ya está en otra cuenta, avisa (la base no deja dos cuentas con el mismo RUT).
     * 3. Actualiza los datos de la persona en Redis (los demás servicios leen de ahí su nombre).
     */
    @Transactional
    public Datos cambiar(Usuario u, CambioDatos c) {
        // 1. Revisión
        String nombre = Validar.nombre(c.nombre());
        if (nombre == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Escribe tu nombre (solo letras, de 2 a 80).");
        String rut = null;
        if (c.rut() != null && !c.rut().isBlank()) {
            rut = Validar.rut(c.rut());
            if (rut == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El RUT no es válido. Revisa el número y el dígito verificador.");
        }
        String celular = null;
        if (c.celular() != null && !c.celular().isBlank()) {
            celular = Validar.celular(c.celular());
            if (celular == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El celular debe ser chileno, por ejemplo +56 9 1234 5678.");
        }
        // 2. Guardado
        u.setNombre(nombre);
        u.setRut(rut);
        u.setRutHuella(cifrado.huella(rut));   // para que la base no deje dos cuentas con el mismo RUT
        u.setTelefono(celular);
        try {
            usuarios.saveAndFlush(u);
        } catch (DataIntegrityViolationException e) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Ese RUT ya está registrado en otra cuenta.");
        }
        // 3. Redis al día
        personas.publicar(u);
        return ver(u);
    }

    // ---------------------------------------------------------------- Direcciones

    public record Direccion(String id, String alias, String calle, String numero, String depto, String comuna,
                            String referencia, boolean principal) {}

    public record DireccionNueva(String alias, String calle, String numero, String depto, String comuna,
                                 String referencia, Boolean principal) {}

    /** Mis direcciones guardadas (sin las borradas), la principal primero. */
    public List<Direccion> direcciones(Usuario u) {
        return db.query("""
                select id::text id, alias, calle, numero, depto, comuna, referencia, principal
                from emprendulce.direcciones where usuario_id = :u and eliminado_en is null
                order by principal desc, creado_en desc""", Map.of("u", u.getId()),
                (r, i) -> new Direccion(r.getString("id"), r.getString("alias"), cifrado.descifrar(r.getString("calle")),
                        cifrado.descifrar(r.getString("numero")), cifrado.descifrar(r.getString("depto")), r.getString("comuna"),
                        cifrado.descifrar(r.getString("referencia")), r.getBoolean("principal")));
    }

    /**
     * Guarda una dirección nueva.
     * 1. Máximo 5. 2. Revisa los campos. 3. La primera queda como principal sola; si piden que sea principal, se cambia.
     */
    @Transactional
    public Direccion agregar(Usuario u, DireccionNueva d) {
        Integer cuantas = db.queryForObject("select count(*) from emprendulce.direcciones where usuario_id = :u and eliminado_en is null",
                Map.of("u", u.getId()), Integer.class);
        if (cuantas != null && cuantas >= MAXIMO_DIRECCIONES) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Puedes guardar hasta " + MAXIMO_DIRECCIONES + " direcciones. Borra una para agregar otra.");
        }
        MapSqlParameterSource p = revisar(d).addValue("u", u.getId());
        UUID id = db.queryForObject("""
                insert into emprendulce.direcciones (usuario_id, alias, calle, numero, depto, comuna, referencia, principal)
                values (:u, :alias, :calle, :numero, :depto, :comuna, :referencia, false) returning id""", p, UUID.class);
        if (Boolean.TRUE.equals(d.principal()) || cuantas == null || cuantas == 0) hacerPrincipal(u, id);
        return buscar(u, id);
    }

    /** Edita una dirección mía. Si no es mía o está borrada, responde que no existe. */
    @Transactional
    public Direccion editar(Usuario u, UUID id, DireccionNueva d) {
        buscar(u, id);
        MapSqlParameterSource p = revisar(d).addValue("u", u.getId()).addValue("id", id);
        db.update("""
                update emprendulce.direcciones set alias = :alias, calle = :calle, numero = :numero, depto = :depto,
                       comuna = :comuna, referencia = :referencia
                where id = :id and usuario_id = :u and eliminado_en is null""", p);
        if (Boolean.TRUE.equals(d.principal())) hacerPrincipal(u, id);
        return buscar(u, id);
    }

    /**
     * Borra una dirección mía. Se esconde (no se borra de verdad) porque puede estar en pedidos antiguos.
     * Si era la principal, la más nueva de las que quedan pasa a ser la principal.
     */
    @Transactional
    public void borrar(Usuario u, UUID id) {
        Direccion d = buscar(u, id);
        db.update("update emprendulce.direcciones set eliminado_en = now(), principal = false where id = :id and usuario_id = :u",
                Map.of("id", id, "u", u.getId()));
        if (d.principal()) {
            List<UUID> otra = db.queryForList("""
                    select id from emprendulce.direcciones where usuario_id = :u and eliminado_en is null
                    order by creado_en desc limit 1""", Map.of("u", u.getId()), UUID.class);
            if (!otra.isEmpty()) hacerPrincipal(u, otra.get(0));
        }
    }

    /** Deja una dirección como la principal (la que sale primero al pagar). Primero apaga las otras: solo puede haber una. */
    @Transactional
    public Direccion principal(Usuario u, UUID id) {
        buscar(u, id);
        hacerPrincipal(u, id);
        return buscar(u, id);
    }

    private void hacerPrincipal(Usuario u, UUID id) {
        db.update("update emprendulce.direcciones set principal = false where usuario_id = :u and principal", Map.of("u", u.getId()));
        db.update("update emprendulce.direcciones set principal = true where id = :id and usuario_id = :u and eliminado_en is null",
                Map.of("id", id, "u", u.getId()));
    }

    /** Busca una dirección MÍA. Si es de otra persona o está borrada, es "no existe" (no se dice que existe para otro). */
    private Direccion buscar(Usuario u, UUID id) {
        return direcciones(u).stream().filter(d -> d.id().equals(id.toString())).findFirst()
                .orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa dirección no existe."));
    }

    /** Revisa y ordena los campos de una dirección. Calle, número y comuna son obligatorios. */
    private MapSqlParameterSource revisar(DireccionNueva d) {
        if (d == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Faltan los datos de la dirección.");
        String alias = Validar.texto(d.alias(), 30, "Nombre de la dirección");
        String calle = Validar.texto(d.calle(), 100, "Calle");
        String numero = Validar.texto(d.numero(), 10, "Número");
        String comuna = Validar.comuna(d.comuna());
        if (calle == null || calle.length() < 2) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Escribe la calle.");
        if (numero == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Escribe el número (o S/N si no tiene).");
        if (comuna == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige una comuna de la Región Metropolitana.");
        // Revisado: calle, número, depto y referencia se guardan cifrados (la comuna no, se usa para filtrar)
        return new MapSqlParameterSource("alias", alias == null ? "Casa" : alias)
                .addValue("calle", cifrado.cifrar(calle)).addValue("numero", cifrado.cifrar(numero))
                .addValue("depto", cifrado.cifrar(Validar.texto(d.depto(), 20, "Depto")))
                .addValue("comuna", comuna)
                .addValue("referencia", cifrado.cifrar(Validar.texto(d.referencia(), 160, "Referencia")));
    }
}
