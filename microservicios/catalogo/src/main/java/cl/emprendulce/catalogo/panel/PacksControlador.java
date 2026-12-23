package cl.emprendulce.catalogo.panel;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.web.bind.annotation.*;

/**
 * Packs sorpresa de la pastelería, SOLO PARA VER en la web.
 * Se crean y se editan en la app (Merma Cero vive allá). FiltroPanel ya revisó que sea pastelería.
 */
@RestController
@RequestMapping("/catalogo/panel/packs")
public class PacksControlador {

    private final NamedParameterJdbcTemplate db;

    public PacksControlador(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    /**
     * Sus packs: los vigentes (retiro todavía no termina) primero, y después los de los últimos 30 días.
     * vendidos = cantidad - disponibles. Los kilos rescatados no se muestran aquí (son de Merma Cero, en la app).
     */
    @GetMapping
    public List<Map<String, Object>> listar(@RequestAttribute(FiltroPanel.PASTELERIA) UUID pasteleria) {
        return db.queryForList("""
                select id::text id, titulo, descripcion, precio_original, precio, cantidad, disponibles,
                       cantidad - disponibles vendidos, retiro_desde, retiro_hasta,
                       retiro_hasta > now() vigente
                from emprendulce.packs_merma
                where pasteleria_id = :pa and retiro_hasta > now() - interval '30 days'
                order by (retiro_hasta > now()) desc, retiro_desde desc limit 50""", Map.of("pa", pasteleria));
    }
}
