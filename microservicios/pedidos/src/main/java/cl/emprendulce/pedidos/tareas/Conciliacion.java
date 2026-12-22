package cl.emprendulce.pedidos.tareas;

import cl.emprendulce.pedidos.pagos.Pagos;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada minuto resuelve los pagos que quedaron a medias (hallazgo 2 de la auditoría):
 * - "por_confirmar": Transbank no respondió al confirmar; se le pregunta cómo quedó.
 * - "reembolso_pendiente": falta devolver la plata; se reintenta.
 * - Pedidos cancelados que todavía tienen un pago aprobado (por ejemplo, si el servicio se cayó
 *   justo entre cancelar y reembolsar): se pasan a "reembolso_pendiente".
 * Solo toma los pagos cuyo próximo intento ya llegó (revisar_en), de a 20 por vuelta.
 */
@Component
public class Conciliacion {

    private static final Logger log = LoggerFactory.getLogger(Conciliacion.class);
    private final NamedParameterJdbcTemplate db;
    private final Pagos pagos;

    public Conciliacion(NamedParameterJdbcTemplate db, Pagos pagos) {
        this.db = db;
        this.pagos = pagos;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 45_000)
    public void resolverPendientes() {
        // 1. Pedidos cancelados con plata cobrada: quedan para reembolso
        int sueltos = db.update("""
                update emprendulce.pagos g set estado = 'reembolso_pendiente', revisar_en = now()
                from emprendulce.pedidos pe
                where pe.id = g.pedido_id and pe.estado = 'cancelado' and g.estado = 'aprobado'""", Map.of());
        if (sueltos > 0) log.warn("{} pagos de pedidos cancelados quedaron para reembolso", sueltos);

        // 2. Los que ya les toca intento
        List<Map<String, Object>> lista = db.queryForList("""
                select id, estado::text estado from emprendulce.pagos
                where estado in ('por_confirmar', 'reembolso_pendiente') and revisar_en <= now()
                order by revisar_en limit 20""", Map.of());
        for (Map<String, Object> p : lista) {
            try {
                if ("por_confirmar".equals(p.get("estado"))) pagos.conciliar(p.get("id"));
                else pagos.devolver(p.get("id"));
            } catch (Exception e) {
                log.error("No se pudo revisar el pago {}: {}", p.get("id"), e.getMessage());
            }
        }
    }
}
