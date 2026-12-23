package cl.emprendulce.postulaciones.postulaciones;

import cl.emprendulce.postulaciones.comun.Cifrado;
import cl.emprendulce.postulaciones.comun.ErrorNegocio;
import cl.emprendulce.postulaciones.comun.Persona;
import cl.emprendulce.postulaciones.comun.Rut;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reglas de las postulaciones.
 * - Postula cualquier clienta con cuenta (una postulación abierta a la vez; si la rechazan, puede volver a postular).
 * - Las fotos y documentos se suben antes al servicio de Archivos (privados) y aquí solo se guardan sus rutas,
 *   revisando que sean de la misma persona.
 * - Solo el admin revisa. Al aprobar: se crea la pastelería, la persona pasa a rol pastelería
 *   (y el trigger de la base le activa la verificación en dos pasos), todo en una transacción.
 */
@Service
public class Postulaciones {

    private final NamedParameterJdbcTemplate db;
    private final Geocodificador geo;
    private final JsonMapper json;
    private final cl.emprendulce.postulaciones.comun.Cifrado cifrado;   // RUT y teléfono van cifrados

    public Postulaciones(NamedParameterJdbcTemplate db, Geocodificador geo, JsonMapper json,
                         cl.emprendulce.postulaciones.comun.Cifrado cifrado) {
        this.cifrado = cifrado;
        this.db = db;
        this.geo = geo;
        this.json = json;
    }

    /** Lo que se necesita para mandar el correo después de cada paso. */
    public record Aviso(String tipo, String numero, Map<String, Object> datos) {}

    // ------------------------------------------------------------------ postulante

    /**
     * Guarda una postulación nueva.
     * 1. Revisa quién postula (no una pastelería ni el admin, y sin otra postulación abierta).
     * 2. Revisa el RUT (dígito verificador y que no tenga ya una pastelería).
     * 3. Revisa que los archivos sean suyos (rutas de su carpeta en Archivos).
     * 4. La guarda y devuelve el aviso para el correo 10.
     */
    @Transactional
    public Aviso postular(Persona p, Formularios.NuevaPostulacion f) {
        // 1. Quién postula
        if (!"cliente".equals(p.rol())) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Tu cuenta ya es de una pastelería o de administración.");
        Integer abiertas = db.queryForObject("select count(*) from emprendulce.postulaciones where usuario_id = :u and estado in ('recibida', 'en_revision')",
                Map.of("u", p.id()), Integer.class);
        if (abiertas != null && abiertas > 0) throw new ErrorNegocio(HttpStatus.CONFLICT, "Ya tienes una postulación en revisión. Te avisaremos por correo.");

        // 2. RUT
        if (!Rut.valido(f.rut())) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El RUT no es válido. Revisa el número y el dígito verificador.");
        String rut = Rut.limpiar(f.rut());
        // El RUT está cifrado en la base: se compara su huella
        String huella = cifrado.huella(rut);
        Integer usado = db.queryForObject("select count(*) from emprendulce.pastelerias where rut_huella = :h", Map.of("h", huella), Integer.class);
        if (usado != null && usado > 0) throw new ErrorNegocio(HttpStatus.CONFLICT, "Ese RUT ya tiene una pastelería en Emprendulce.");

        // 3. Archivos: solo rutas de su propia carpeta, con nombre al azar y la extensión que corresponde
        Pattern foto = Pattern.compile("^/api/archivos/postulaciones/" + p.id() + "/[0-9a-f-]{36}\\.webp$");
        Pattern doc = Pattern.compile("^/api/archivos/postulaciones/" + p.id() + "/[0-9a-f-]{36}\\.(webp|pdf)$");
        List<String> fotos = f.fotos().stream().distinct().toList();
        if (fotos.stream().anyMatch(r -> r == null || !foto.matcher(r).matches())) throw archivoRaro();
        if (!doc.matcher(f.resolucion()).matches()) throw archivoRaro();
        if (f.fotoLocal() != null && !f.fotoLocal().isBlank() && !foto.matcher(f.fotoLocal()).matches()) throw archivoRaro();

        // 4. Guardar
        var fila = db.queryForMap("""
                insert into emprendulce.postulaciones (usuario_id, nombre_pasteleria, rut, rut_huella, comuna, descripcion, resolucion_sanitaria,
                                                       telefono, direccion, fotos, foto_local)
                values (:u, :nombre, :rut, :huella, :comuna, :desc, :res, :tel, :dir, cast(:fotos as jsonb), :local)
                returning id, numero""",
                new MapSqlParameterSource("u", p.id()).addValue("nombre", f.nombrePasteleria().strip()).addValue("rut", cifrado.cifrar(rut)).addValue("huella", huella)
                        .addValue("comuna", f.comuna().strip()).addValue("desc", f.descripcionLimpia()).addValue("res", f.resolucion())
                        .addValue("tel", cifrado.cifrar(f.telefonoLimpio())).addValue("dir", f.direccion().strip())
                        .addValue("fotos", json.writeValueAsString(fotos))
                        .addValue("local", f.fotoLocal() == null || f.fotoLocal().isBlank() ? null : f.fotoLocal()));
        String numero = numero(fila.get("numero"));
        return new Aviso("POSTULACION_RECIBIDA", numero, Map.of("correo", p.correo(), "nombre", p.nombre(), "numero", numero,
                "pasteleria", f.nombrePasteleria().strip(), "comuna", f.comuna().strip()));
    }

    /** La última postulación de la persona (o vacío si nunca postuló). */
    public Map<String, Object> mia(Persona p) {
        var filas = db.queryForList("""
                select po.numero, po.nombre_pasteleria, po.estado::text estado, po.motivo_rechazo, po.creado_en, po.revisada_en, pa.slug
                from emprendulce.postulaciones po left join emprendulce.pastelerias pa on pa.postulacion_id = po.id
                where po.usuario_id = :u order by po.creado_en desc limit 1""", Map.of("u", p.id()));
        if (filas.isEmpty()) return Map.of();
        Map<String, Object> m = new LinkedHashMap<>(filas.get(0));
        m.put("numero", numero(m.get("numero")));
        return m;
    }

    // ------------------------------------------------------------------ admin

    /** Postulaciones para revisar (pendientes) o ya revisadas, con todo lo que el admin necesita ver. */
    public Map<String, Object> lista(Persona p, boolean pendientes) {
        soloAdmin(p);
        List<Map<String, Object>> filas = db.queryForList("""
                select po.id, po.numero, po.nombre_pasteleria, po.rut, po.comuna, po.direccion, po.telefono, po.descripcion,
                       po.fotos::text fotos, po.foto_local, po.resolucion_sanitaria, po.estado::text estado, po.motivo_rechazo,
                       po.creado_en, po.revisada_en, u.nombre duena, u.correo::text correo,
                       (select count(*) from emprendulce.postulaciones o where o.usuario_id = po.usuario_id and o.estado = 'rechazada' and o.id <> po.id) rechazos_previos
                from emprendulce.postulaciones po join emprendulce.usuarios u on u.id = po.usuario_id
                where (:pend and po.estado in ('recibida', 'en_revision')) or (not :pend and po.estado in ('aprobada', 'rechazada'))
                order by case when :pend then po.creado_en end asc, po.revisada_en desc nulls last limit 50""",
                Map.of("pend", pendientes));
        List<Map<String, Object>> salida = new ArrayList<>();
        for (Map<String, Object> f : filas) {
            Map<String, Object> m = new LinkedHashMap<>(f);
            m.put("numero", numero(f.get("numero")));
            m.put("rut", cifrado.descifrar((String) f.get("rut")));            // el admin los ve descifrados
            m.put("telefono", cifrado.descifrar((String) f.get("telefono")));
            m.put("fotos", json.readValue((String) f.get("fotos"), List.class));
            salida.add(m);
        }
        Integer cuantas = db.queryForObject("select count(*) from emprendulce.postulaciones where estado in ('recibida', 'en_revision')", Map.of(), Integer.class);
        return Map.of("postulaciones", salida, "pendientes", cuantas == null ? 0 : cuantas);
    }

    /**
     * El admin decide.
     * Aprobar: crea la pastelería con su dirección en el mapa, cambia el rol de la persona y marca la postulación.
     * Rechazar: guarda el motivo. Las dos cosas quedan con el id del admin para la auditoría.
     */
    @Transactional
    public Aviso decidir(Persona admin, UUID id, Formularios.Decision d) {
        soloAdmin(admin);
        var filas = db.queryForList("""
                select po.id, po.numero, po.usuario_id, po.nombre_pasteleria, po.rut, po.rut_huella, po.comuna, po.direccion, po.descripcion,
                       po.estado::text estado, u.nombre, u.correo::text correo
                from emprendulce.postulaciones po join emprendulce.usuarios u on u.id = po.usuario_id
                where po.id = :id for update of po""", Map.of("id", id));
        if (filas.isEmpty()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa postulación no existe.");
        var po = filas.get(0);
        if (!List.of("recibida", "en_revision").contains(po.get("estado"))) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Esa postulación ya fue revisada.");
        }
        db.queryForObject("select set_config('emprendulce.usuario', :u, true)", Map.of("u", admin.id().toString()), String.class);
        String numero = numero(po.get("numero"));
        String nombre = (String) po.get("nombre_pasteleria");

        if (!d.aprobar()) {
            String motivo = d.motivo() == null ? "" : d.motivo().replaceAll("<[^>]*>", "").strip();
            if (motivo.length() < 10) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Escribe el motivo del rechazo (le llega por correo a la postulante).");
            db.update("update emprendulce.postulaciones set estado = 'rechazada', motivo_rechazo = :m, revisada_por = :a where id = :id",
                    Map.of("m", motivo, "a", admin.id(), "id", id));
            return new Aviso("POSTULACION_RECHAZADA", numero, Map.of("correo", po.get("correo"), "nombre", po.get("nombre"),
                    "pasteleria", nombre, "motivo", motivo));
        }

        // Aprobar: dirección en el mapa, dirección corta única y la pastelería nueva
        String direccion = po.get("direccion") == null ? "" : (String) po.get("direccion");
        Geocodificador.Punto punto = geo.ubicar(direccion, (String) po.get("comuna"));
        String slug = slugUnico(nombre);
        UUID pasteleria = db.queryForObject("""
                insert into emprendulce.pastelerias (usuario_id, postulacion_id, nombre, slug, rut, rut_huella, historia, direccion, comuna, ubicacion)
                values (:u, :po, :nombre, :slug, :rut, :huella, :historia, :dir, :comuna, ST_MakePoint(:lng, :lat)::geography)
                returning id""",
                new MapSqlParameterSource("u", po.get("usuario_id")).addValue("po", id).addValue("nombre", nombre).addValue("slug", slug)
                        // El RUT pasa tal cual (ya cifrado) con su huella; si era antiguo sin cifrar, se cifra aquí
                        .addValue("rut", Cifrado.esCifrado((String) po.get("rut")) ? po.get("rut") : cifrado.cifrar((String) po.get("rut")))
                        .addValue("huella", po.get("rut_huella") != null ? po.get("rut_huella") : cifrado.huella(cifrado.descifrar((String) po.get("rut"))))
                        .addValue("historia", po.get("descripcion"))
                        .addValue("dir", direccion.isBlank() ? po.get("comuna") : direccion).addValue("comuna", po.get("comuna"))
                        .addValue("lat", punto.lat()).addValue("lng", punto.lng()), UUID.class);
        db.update("update emprendulce.postulaciones set estado = 'aprobada', revisada_por = :a where id = :id", Map.of("a", admin.id(), "id", id));
        // El cambio de rol a pastelería ya no se hace aquí: lo hace Usuarios (dueño de esa tabla) al recibir
        // el evento POSTULACION_APROBADA, que lleva usuarioId y pasteleriaId. Usuarios también corta
        // las sesiones de clienta, para que el panel pida el código (auditoría, hallazgo 5).
        String producto = d.producto() == null || d.producto().isBlank() ? "propuesta" : d.producto().strip();
        return new Aviso("POSTULACION_APROBADA", numero, Map.of("correo", po.get("correo"), "nombre", po.get("nombre"),
                "pasteleria", nombre, "producto", producto, "slug", slug, "pasteleriaId", pasteleria.toString(), "ubicacion", punto.origen(),
                "usuarioId", po.get("usuario_id").toString()));
    }

    // ------------------------------------------------------------------ ayudantes

    /**
     * Dirección corta para la página de la pastelería: "Dulzura Andina" -> "dulzura-andina".
     * Si ya existe, le agrega -2, -3...
     */
    String slugUnico(String nombre) {
        String base = Normalizer.normalize(nombre.toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("^(pasteleria|reposteria)\\s+", "").replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.length() > 80) base = base.substring(0, 80);
        if (base.isEmpty()) base = "pasteleria";
        String slug = base;
        for (int i = 2; db.queryForObject("select count(*) from emprendulce.pastelerias where slug = :s", Map.of("s", slug), Integer.class) > 0; i++) {
            slug = base + "-" + i;
        }
        return slug;
    }

    /** 12 -> "P-00012" */
    static String numero(Object n) {
        return String.format("P-%05d", ((Number) n).intValue());
    }

    private static void soloAdmin(Persona p) {
        if (!p.esAdmin()) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Esta parte es solo para el administrador.");
    }

    private static ErrorNegocio archivoRaro() {
        return new ErrorNegocio(HttpStatus.BAD_REQUEST, "Uno de los archivos no corresponde. Vuelve a subir tus fotos y documentos.");
    }
}
