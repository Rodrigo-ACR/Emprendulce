package cl.emprendulce.catalogo.panel;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Avisos del panel de la pastelería: cosas de su tienda que conviene revisar.
 * Solo cuenta (no cambia nada). Los avisos de pedidos los da Pedidos en su resumen.
 */
@Service
public class PanelAvisos {

    private final NamedParameterJdbcTemplate db;

    public PanelAvisos(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    /**
     * Arma los avisos:
     * 1. Productos visibles sin foto y productos ocultos.
     * 2. Reseñas sin responder.
     * 3. Si la tienda está pausada y el próximo período cerrado (de hoy en adelante).
     * 4. Lo que le falta al perfil (historia, fotos, horarios, contacto).
     */
    public Map<String, Object> avisos(UUID pasteleria) {
        var p = new MapSqlParameterSource("pa", pasteleria);
        Map<String, Object> r = new LinkedHashMap<>();
        // 1. Productos
        r.putAll(db.queryForMap("""
                select count(*) filter (where visible and foto is null) productos_sin_foto,
                       count(*) filter (where not visible) productos_ocultos,
                       count(*) filter (where visible) productos_visibles
                from emprendulce.productos where pasteleria_id = :pa and eliminado_en is null""", p));
        // 2. Reseñas
        r.put("resenas_sin_responder", db.queryForObject("""
                select count(*) from emprendulce.resenas where pasteleria_id = :pa and estado = 'publicada' and respuesta is null""", p, Integer.class));
        // 3 y 4. La tienda
        Map<String, Object> t = db.queryForMap("""
                select pausada, nombre, historia is null or historia = '' sin_historia, foto_chef is null sin_foto_chef, foto_local is null sin_foto_local,
                       instagram is null and whatsapp is null sin_contacto,
                       not exists (select 1 from emprendulce.horarios h where h.pasteleria_id = pa.id) sin_horarios
                from emprendulce.pastelerias pa where id = :pa""", p);
        r.put("nombre", t.get("nombre"));
        r.put("pausada", t.get("pausada"));
        List<String> falta = new java.util.ArrayList<>();
        if (Boolean.TRUE.equals(t.get("sin_historia"))) falta.add("historia");
        if (Boolean.TRUE.equals(t.get("sin_foto_chef"))) falta.add("foto de la chef");
        if (Boolean.TRUE.equals(t.get("sin_foto_local"))) falta.add("foto del local");
        if (Boolean.TRUE.equals(t.get("sin_horarios"))) falta.add("horarios");
        if (Boolean.TRUE.equals(t.get("sin_contacto"))) falta.add("Instagram o WhatsApp");
        r.put("perfil_falta", falta);
        List<Map<String, Object>> cerrado = db.queryForList("""
                select desde::text desde, hasta::text hasta, motivo from emprendulce.dias_cerrados
                where pasteleria_id = :pa and hasta >= (now() at time zone 'America/Santiago')::date order by desde limit 1""", p);
        r.put("proximo_cerrado", cerrado.isEmpty() ? null : cerrado.get(0));
        return r;
    }
}
