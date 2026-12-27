package cl.emprendulce.produccion.avisos;

import cl.emprendulce.produccion.comun.Eventos;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Todos los días a las 8:00 (hora de Chile): a cada pastelería activa que tenga pedidos para hoy
 * o insumos por acabarse le manda RESUMEN_DEL_DIA (Notificaciones lo lleva al celular).
 * Las que no tienen nada que contar no reciben aviso: así no se vuelve molesto.
 */
@Component
public class ResumenDiario {

    private static final Logger log = LoggerFactory.getLogger(ResumenDiario.class);
    static final ZoneId CHILE = ZoneId.of("America/Santiago");
    /** Cuántos insumos se nombran en el aviso (el resto se ve en la app). */
    static final int MAX_INSUMOS = 4;

    private final NamedParameterJdbcTemplate db;
    private final Eventos eventos;

    public ResumenDiario(NamedParameterJdbcTemplate db, Eventos eventos) {
        this.db = db;
        this.eventos = eventos;
    }

    /** Un resumen ya armado, para una pastelería. */
    public record Resumen(UUID usuarioId, int pedidosHoy, int productosHoy, List<String> insumosBajos) {}

    @Scheduled(cron = "${emprendulce.resumen-cron}", zone = "America/Santiago")
    public void mandar() {
        List<Resumen> lista = armar(LocalDate.now(CHILE));
        for (Resumen r : lista) {
            eventos.publicar("RESUMEN_DEL_DIA", r.usuarioId().toString(), Map.of(
                    "pedidosHoy", r.pedidosHoy(), "productosHoy", r.productosHoy(), "insumosBajos", r.insumosBajos()));
        }
        log.info("Resumen de la mañana enviado a {} pastelerías", lista.size());
    }

    /**
     * Arma los resúmenes del día: 1) pedidos que se entregan hoy y cuántos productos distintos hay que hornear,
     * 2) insumos con stock igual o menor al mínimo. Solo pastelerías activas y no pausadas.
     */
    public List<Resumen> armar(LocalDate hoy) {
        Map<UUID, int[]> pedidos = new HashMap<>();          // usuario -> [pedidos, productos distintos]
        db.query("""
                select pa.usuario_id, count(distinct pe.id)::int pedidos, count(distinct pi.producto_id)::int productos
                from catalogo.pastelerias pa
                join pedidos.pedidos pe on pe.pasteleria_id = pa.id
                join pedidos.pedido_items pi on pi.pedido_id = pe.id
                where pa.estado = 'activa' and not pa.pausada
                  and pe.estado in ('pagado', 'aceptado', 'preparando', 'listo')
                  and (pe.entrega_programada at time zone 'America/Santiago')::date = :hoy
                group by pa.usuario_id""", new MapSqlParameterSource("hoy", hoy),
                rs -> { pedidos.put((UUID) rs.getObject("usuario_id"), new int[] {rs.getInt("pedidos"), rs.getInt("productos")}); });

        Map<UUID, List<String>> bajos = new HashMap<>();
        db.query("""
                select pa.usuario_id, i.nombre
                from inventario.ingredientes i join catalogo.pastelerias pa on pa.id = i.pasteleria_id
                where pa.estado = 'activa' and not pa.pausada and i.stock <= i.stock_minimo and i.stock_minimo > 0
                order by pa.usuario_id, i.stock / nullif(i.stock_minimo, 0), i.nombre""", Map.of(),
                rs -> { bajos.computeIfAbsent((UUID) rs.getObject("usuario_id"), k -> new ArrayList<>()).add(rs.getString("nombre")); });

        // Junta las dos listas: cualquiera de las dos basta para mandar aviso
        List<Resumen> r = new ArrayList<>();
        var usuarios = new java.util.LinkedHashSet<UUID>(pedidos.keySet());
        usuarios.addAll(bajos.keySet());
        for (UUID u : usuarios) {
            int[] p = pedidos.getOrDefault(u, new int[2]);
            List<String> b = bajos.getOrDefault(u, List.of());
            r.add(new Resumen(u, p[0], p[1], b.subList(0, Math.min(MAX_INSUMOS, b.size()))));
        }
        return r;
    }
}
