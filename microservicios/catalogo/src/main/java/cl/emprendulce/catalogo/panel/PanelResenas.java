package cl.emprendulce.catalogo.panel;

import cl.emprendulce.catalogo.comun.ErrorNegocio;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reseñas de la pastelería en su panel: las ve todas y puede responderlas.
 * Solo puede tocar la respuesta (nunca las estrellas ni el texto de la clienta), y solo de reseñas publicadas suyas.
 */
@Service
public class PanelResenas {

    /** Largo máximo de una respuesta (igual que en la base). */
    static final int MAXIMO = 600;
    /** Cuántas reseñas trae cada página. */
    static final int POR_PAGINA = 20;
    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.of("es", "CL"));

    private final NamedParameterJdbcTemplate db;

    public PanelResenas(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    /** Una reseña como la ve la pastelería (con el producto y su respuesta). */
    public record ResenaPanel(String id, int estrellas, String texto, String autora, String avatar, java.util.Map<String, String> colores,
                              String producto, String fecha, String respuesta, String respondidaEn) {}

    /** El resumen de arriba y la página pedida. */
    public record Lista(int total, int sinResponder, double promedio, List<ResenaPanel> resenas, boolean hayMas) {}

    /**
     * Lista las reseñas publicadas de la pastelería, de la más nueva a la más antigua.
     * filtro: "sin-responder" muestra solo las que no tienen respuesta; cualquier otra cosa, todas.
     */
    public Lista listar(UUID pasteleria, String filtro, int pagina) {
        boolean soloSin = "sin-responder".equals(filtro);
        int p = Math.max(0, pagina);
        var params = new MapSqlParameterSource("pa", pasteleria).addValue("limite", POR_PAGINA + 1).addValue("desde", p * POR_PAGINA);
        // 1. Resumen: cuántas hay, cuántas faltan por responder y el promedio
        Object[] r = db.queryForObject("""
                select count(*) total, count(*) filter (where respuesta is null) sin, coalesce(round(avg(estrellas)::numeric, 1), 0) promedio
                from emprendulce.resenas where pasteleria_id = :pa and estado = 'publicada'""", params,
                (rs, i) -> new Object[] {rs.getInt("total"), rs.getInt("sin"), rs.getDouble("promedio")});
        // 2. La página (se pide una de más para saber si hay otra página)
        List<ResenaPanel> filas = db.query("""
                select r.id::text id, r.estrellas, r.texto, split_part(u.nombre, ' ', 1) autora, u.avatar->>'avatar' avatar,
                       u.avatar->>'colores' colores, pr.nombre producto, r.creado_en, r.respuesta, r.respondida_en
                from emprendulce.resenas r
                join emprendulce.usuarios u on u.id = r.clienta_id
                left join emprendulce.productos pr on pr.id = r.producto_id
                where r.pasteleria_id = :pa and r.estado = 'publicada'""" + (soloSin ? " and r.respuesta is null" : "")
                + " order by r.creado_en desc limit :limite offset :desde", params,
                (rs, i) -> new ResenaPanel(rs.getString("id"), rs.getInt("estrellas"), rs.getString("texto"), rs.getString("autora"),
                        cl.emprendulce.catalogo.publico.CatalogoRepositorio.avatar(rs.getString("avatar")),
                        cl.emprendulce.catalogo.publico.CatalogoRepositorio.colores(rs.getString("colores")),
                        rs.getString("producto"), rs.getObject("creado_en", java.time.OffsetDateTime.class).format(DIA),
                        rs.getString("respuesta"),
                        rs.getObject("respondida_en") == null ? null : rs.getObject("respondida_en", java.time.OffsetDateTime.class).format(DIA)));
        boolean hayMas = filas.size() > POR_PAGINA;
        return new Lista((int) r[0], (int) r[1], (double) r[2], hayMas ? filas.subList(0, POR_PAGINA) : filas, hayMas);
    }

    /**
     * Guarda (o cambia) la respuesta a una reseña.
     * 1. Limpia el texto: sin etiquetas HTML ni espacios de más; vacío = quitar la respuesta.
     * 2. Solo cambia reseñas publicadas de ESTA pastelería; si no, "no existe" (no se dice si es de otra).
     */
    @Transactional
    public ResenaPanel responder(UUID pasteleria, UUID id, String texto) {
        String limpio = texto == null ? "" : texto.replaceAll("<[^>]*>", "").replaceAll("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]", "").strip();
        if (limpio.length() > MAXIMO) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La respuesta puede tener hasta 600 letras.");
        if (!limpio.isEmpty() && limpio.length() < 2) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Escribe una respuesta un poco más larga.");
        int n = db.update("""
                update emprendulce.resenas set respuesta = cast(:texto as varchar), respondida_en = case when cast(:texto as varchar) is null then null else now() end
                where id = :id and pasteleria_id = :pa and estado = 'publicada'""",
                new MapSqlParameterSource("texto", limpio.isEmpty() ? null : limpio).addValue("id", id).addValue("pa", pasteleria));
        if (n == 0) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa reseña no existe.");
        return una(pasteleria, id);
    }

    /** Una reseña ya guardada (para devolverla después de responder). */
    private ResenaPanel una(UUID pasteleria, UUID id) {
        return db.queryForObject("""
                select r.id::text id, r.estrellas, r.texto, split_part(u.nombre, ' ', 1) autora, u.avatar->>'avatar' avatar,
                       u.avatar->>'colores' colores, pr.nombre producto, r.creado_en, r.respuesta, r.respondida_en
                from emprendulce.resenas r
                join emprendulce.usuarios u on u.id = r.clienta_id
                left join emprendulce.productos pr on pr.id = r.producto_id
                where r.id = :id and r.pasteleria_id = :pa""", new MapSqlParameterSource("id", id).addValue("pa", pasteleria),
                (rs, i) -> new ResenaPanel(rs.getString("id"), rs.getInt("estrellas"), rs.getString("texto"), rs.getString("autora"),
                        cl.emprendulce.catalogo.publico.CatalogoRepositorio.avatar(rs.getString("avatar")),
                        cl.emprendulce.catalogo.publico.CatalogoRepositorio.colores(rs.getString("colores")),
                        rs.getString("producto"), rs.getObject("creado_en", java.time.OffsetDateTime.class).format(DIA),
                        rs.getString("respuesta"),
                        rs.getObject("respondida_en") == null ? null : rs.getObject("respondida_en", java.time.OffsetDateTime.class).format(DIA)));
    }
}
