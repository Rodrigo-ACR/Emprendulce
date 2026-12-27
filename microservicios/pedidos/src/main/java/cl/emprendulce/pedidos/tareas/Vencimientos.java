package cl.emprendulce.pedidos.tareas;

import cl.emprendulce.pedidos.comun.Eventos;
import cl.emprendulce.pedidos.pagos.Pagos;
import cl.emprendulce.pedidos.pedidos.Pedidos;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Cada minuto:
 * 1. A los pedidos pagados que vencen en 5 minutos o menos, les manda una sola vez el aviso PEDIDO_POR_VENCER
 *    (Notificaciones lo manda al celular de la pastelería).
 * 2. Los pedidos pagados que la pastelería no aceptó a tiempo se cancelan solos, se devuelve la plata
 *    (así lo dice el correo 13) y se publica PEDIDO_VENCIDO (aviso a la pastelería y correo 18 a la clienta).
 */
@Component
public class Vencimientos {

    private static final Logger log = LoggerFactory.getLogger(Vencimientos.class);
    /** Cuántos minutos antes de vencer se avisa. */
    static final int MINUTOS_AVISO = 5;

    private final NamedParameterJdbcTemplate db;
    private final Pagos pagos;
    private final Pedidos pedidos;
    private final Eventos eventos;

    public Vencimientos(NamedParameterJdbcTemplate db, Pagos pagos, Pedidos pedidos, Eventos eventos) {
        this.db = db;
        this.pagos = pagos;
        this.pedidos = pedidos;
        this.eventos = eventos;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void revisar() {
        avisarPorVencer();
        cancelarNoAceptados();
    }

    /** Marca y avisa los que vencen pronto (el update con returning evita avisar dos veces aunque haya dos copias del servicio). */
    public void avisarPorVencer() {
        List<String> pronto = db.queryForList("""
                update pedidos.pedidos set aviso_vencer_en = now()
                where estado = 'pagado' and aviso_vencer_en is null
                  and aceptar_antes > now() and aceptar_antes <= now() + make_interval(mins => :m)
                returning codigo""", Map.of("m", MINUTOS_AVISO), String.class);
        for (String codigo : pronto) {
            try {
                Map<String, Object> datos = pedidos.datosCorreo(codigo);
                datos.put("minutos", MINUTOS_AVISO);
                eventos.publicar("PEDIDO_POR_VENCER", codigo, datos);
            } catch (Exception e) {
                log.error("No se pudo avisar que vence el pedido {}: {}", codigo, e.getMessage());
            }
        }
    }

    /** Cancela los vencidos, devuelve la plata y avisa. */
    public void cancelarNoAceptados() {
        List<String> vencidos = db.queryForList(
                "update pedidos.pedidos set estado = 'cancelado' where estado = 'pagado' and aceptar_antes < now() returning codigo",
                Map.of(), String.class);
        for (String codigo : vencidos) {
            log.info("Pedido {} cancelado: la pastelería no lo aceptó a tiempo", codigo);
            pagos.reembolsar(codigo);
            try {
                eventos.publicar("PEDIDO_VENCIDO", codigo, pedidos.datosCorreo(codigo));
            } catch (Exception e) {
                log.error("No se pudo avisar el pedido vencido {}: {}", codigo, e.getMessage());
            }
        }
    }
}
