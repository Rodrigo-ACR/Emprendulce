package cl.emprendulce.reportes.admin;

import cl.emprendulce.reportes.comun.ErrorNegocio;
import cl.emprendulce.reportes.comun.Persona;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lo que el admin modera: las pastelerías (verificar, suspender) y las reseñas reportadas.
 * Y una sola cosa para cualquier persona con cuenta: reportar una reseña.
 */
@Service
public class Moderacion {

    /** Motivos para reportar una reseña (los mismos botones de la web). */
    public static final List<String> MOTIVOS = List.of("Lenguaje ofensivo", "Publicidad", "No es del producto", "Posible reseña falsa", "Datos personales", "Otro");
    static final int REPORTES_POR_DIA = 10;

    private final NamedParameterJdbcTemplate db;
    private final StringRedisTemplate redis;

    public Moderacion(NamedParameterJdbcTemplate db, StringRedisTemplate redis) {
        this.db = db;
        this.redis = redis;
    }

    // ------------------------------------------------------------------ pastelerías

    /** Pastelerías con sus cifras del mes. Filtra por nombre o comuna (q) y por estado. */
    public List<Map<String, Object>> pastelerias(Persona p, String q, String estado) {
        Cifras.soloAdmin(p);
        String buscar = q == null || q.isBlank() ? null : "%" + q.strip().toLowerCase().replace("%", "") + "%";
        return db.queryForList("""
                select pa.id, pa.nombre, pa.slug, pa.comuna, pa.estado::text estado, pa.verificada, pa.promedio_estrellas promedio,
                       pa.total_resenas, pa.creado_en, u.nombre duena,
                       (select count(*) from emprendulce.productos pr where pr.pasteleria_id = pa.id and pr.eliminado_en is null) productos,
                       (select count(*) from emprendulce.pedidos pe where pe.pasteleria_id = pa.id and %1$s and pe.creado_en >= %2$s) pedidos_mes,
                       (select coalesce(sum(pe.subtotal), 0) from emprendulce.pedidos pe where pe.pasteleria_id = pa.id and %1$s and pe.creado_en >= %2$s) ventas_mes
                from emprendulce.pastelerias pa join emprendulce.usuarios u on u.id = pa.usuario_id
                where (cast(:q as text) is null or lower(pa.nombre) like :q or lower(pa.comuna) like :q)
                  and (cast(:estado as text) is null or pa.estado::text = :estado)
                order by pa.estado = 'suspendida', pa.nombre""".formatted(Cifras.VENTA, Cifras.inicio("month")),
                new MapSqlParameterSource("q", buscar).addValue("estado", estado == null || estado.isBlank() ? null : estado));
    }

    /**
     * Cambia el sello de verificada o suspende/reactiva una pastelería.
     * Suspendida: desaparece del catálogo, de Miga y no recibe pedidos nuevos (todos filtran por estado activa).
     * Los pedidos que ya tiene siguen su curso.
     */
    @Transactional
    public Map<String, Object> cambiarPasteleria(Persona p, UUID id, Boolean verificada, String estado) {
        Cifras.soloAdmin(p);
        if (estado != null && !List.of("activa", "suspendida").contains(estado)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El admin solo puede activar o suspender una pastelería.");
        }
        db.queryForObject("select set_config('emprendulce.usuario', :u, true)", Map.of("u", p.id().toString()), String.class);
        int n = db.update("""
                update emprendulce.pastelerias set verificada = coalesce(:v, verificada),
                       estado = coalesce(cast(:e as emprendulce.estado_pasteleria), estado), actualizado_en = now()
                where id = :id""", new MapSqlParameterSource("v", verificada).addValue("e", estado).addValue("id", id));
        if (n == 0) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa pastelería no existe.");
        return db.queryForMap("select id, nombre, estado::text estado, verificada from emprendulce.pastelerias where id = :id", Map.of("id", id));
    }

    // ------------------------------------------------------------------ reseñas

    /** Reseñas reportadas que el admin no ha revisado. Solo el primer nombre de quien escribió. */
    public List<Map<String, Object>> reportadas(Persona p) {
        Cifras.soloAdmin(p);
        return db.queryForList("""
                select r.id, r.estrellas, r.texto, r.respuesta, r.motivo_reporte, r.reportada_en, r.creado_en,
                       split_part(u.nombre, ' ', 1) autora, pa.nombre pasteleria, pa.slug
                from emprendulce.resenas r
                join emprendulce.usuarios u on u.id = r.clienta_id
                join emprendulce.pastelerias pa on pa.id = r.pasteleria_id
                where r.reportada_en is not null and r.estado = 'publicada'
                order by r.reportada_en""", Map.of());
    }

    /**
     * El admin decide sobre una reseña reportada:
     * - ocultar: deja de verse y deja de contar en las estrellas (el trigger recalcula el promedio).
     * - mantener: se queda publicada y no se puede volver a reportar.
     */
    @Transactional
    public void moderarResena(Persona p, UUID id, String accion) {
        Cifras.soloAdmin(p);
        if (!List.of("ocultar", "mantener").contains(accion)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige ocultar o mantener.");
        db.queryForObject("select set_config('emprendulce.usuario', :u, true)", Map.of("u", p.id().toString()), String.class);
        int n = db.update("""
                update emprendulce.resenas set estado = case when :a = 'ocultar' then 'oculta'::emprendulce.estado_resena else estado end,
                       reportada_en = null, revisada_por = :admin
                where id = :id and reportada_en is not null and estado = 'publicada'""",
                Map.of("a", accion, "admin", p.id(), "id", id));
        if (n == 0) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa reseña no está esperando revisión.");
    }

    /**
     * Cualquier persona con cuenta reporta una reseña publicada.
     * No la esconde: solo la marca para el admin. Si ya está marcada o el admin ya la revisó, no hace nada.
     * Máximo 10 reportes al día por persona (para que nadie llene la bandeja del admin).
     */
    public void reportar(Persona p, UUID id, String motivo) {
        if (!MOTIVOS.contains(motivo)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige un motivo de la lista.");
        String clave = "ed:reportes:" + p.id() + ":" + LocalDate.now(ZoneId.of("America/Santiago"));
        Long hoy = redis.opsForValue().increment(clave);
        if (hoy != null && hoy == 1) redis.expire(clave, java.time.Duration.ofDays(1));
        if (hoy != null && hoy > REPORTES_POR_DIA) throw new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "Ya reportaste varias reseñas hoy. Gracias, las estamos revisando.");
        Integer existe = db.queryForObject("select count(*) from emprendulce.resenas where id = :id and estado = 'publicada'", Map.of("id", id), Integer.class);
        if (existe == null || existe == 0) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa reseña no existe.");
        db.update("""
                update emprendulce.resenas set motivo_reporte = :m, reportada_por = :u, reportada_en = now()
                where id = :id and reportada_en is null and revisada_por is null""", Map.of("m", motivo, "u", p.id(), "id", id));
    }
}
