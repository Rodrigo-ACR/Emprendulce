package cl.emprendulce.catalogo.panel;

import cl.emprendulce.catalogo.comun.ErrorNegocio;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Mi tienda": los datos que la pastelería puede cambiar de su perfil público.
 * El nombre, el RUT y la dirección no se cambian desde aquí, porque se revisaron al aprobar la postulación
 * (la dirección además marca dónde está en el mapa).
 */
@Service
public class PanelTienda {

    private final NamedParameterJdbcTemplate db;

    public PanelTienda(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    public record Horario(int dia, String abre, String cierra) {}

    public record Tienda(String nombre, String slug, String direccion, String comuna, String historia, String fotoChef,
                         String fotoLocal, String tema, double radioDespachoKm, int costoDespacho, boolean verificada,
                         List<Horario> horarios) {}

    /** Esta parte lee los datos de la tienda y sus horarios. */
    public Tienda leer(UUID pasteleria) {
        var p = new MapSqlParameterSource("pa", pasteleria);
        List<Horario> horarios = db.query("""
                select dia, to_char(abre, 'HH24:MI') abre, to_char(cierra, 'HH24:MI') cierra
                from emprendulce.horarios where pasteleria_id = :pa order by dia""", p,
                (r, i) -> new Horario(r.getInt("dia"), r.getString("abre"), r.getString("cierra")));
        return db.queryForObject("select * from emprendulce.pastelerias where id = :pa", p,
                (r, i) -> new Tienda(r.getString("nombre"), r.getString("slug"), r.getString("direccion"), r.getString("comuna"),
                        r.getString("historia"), r.getString("foto_chef"), r.getString("foto_local"), r.getString("tema"),
                        r.getDouble("radio_despacho_km"), r.getInt("costo_despacho"), r.getBoolean("verificada"), horarios));
    }

    /**
     * Esta parte guarda los cambios, todo junto en una transacción:
     * 1. Revisa los horarios (un día solo una vez, y que cierre después de abrir).
     * 2. Actualiza los datos de la pastelería.
     * 3. Reemplaza los horarios por los nuevos.
     */
    @Transactional
    public Tienda guardar(UUID pasteleria, String uid, TiendaForm f) {
        // 1. Horarios
        Set<Integer> dias = new HashSet<>();
        for (TiendaForm.HorarioForm h : f.horarios()) {
            if (!dias.add(h.dia())) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Hay un día repetido en los horarios.");
            if (h.cierra().compareTo(h.abre()) <= 0) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La hora de cierre debe ser después de la de apertura.");
        }
        db.queryForObject("select set_config('emprendulce.usuario', :uid, true)", new MapSqlParameterSource("uid", uid), String.class);

        // 2. Datos de la pastelería
        db.update("""
                update emprendulce.pastelerias
                set historia = :historia, tema = :tema, radio_despacho_km = :radio, costo_despacho = :costo, actualizado_en = now()
                where id = :pa""",
                new MapSqlParameterSource("historia", f.historiaLimpia()).addValue("tema", f.tema())
                        .addValue("radio", f.radioDespachoKm()).addValue("costo", f.costoDespacho()).addValue("pa", pasteleria));

        // 3. Horarios nuevos
        db.update("delete from emprendulce.horarios where pasteleria_id = :pa", Map.of("pa", pasteleria));
        for (TiendaForm.HorarioForm h : f.horarios()) {
            db.update("insert into emprendulce.horarios (pasteleria_id, dia, abre, cierra) values (:pa, :dia, :abre::time, :cierra::time)",
                    new MapSqlParameterSource("pa", pasteleria).addValue("dia", h.dia()).addValue("abre", h.abre()).addValue("cierra", h.cierra()));
        }
        return leer(pasteleria);
    }
}
