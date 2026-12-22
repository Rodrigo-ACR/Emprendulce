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
 * Cada minuto: los pedidos pagados que la pastelería no aceptó en 15 minutos se cancelan solos
 * y se devuelve la plata a la clienta (así lo dice el correo 13).
 */
@Component
public class Vencimientos {

    private static final Logger log = LoggerFactory.getLogger(Vencimientos.class);
    private final NamedParameterJdbcTemplate db;
    private final Pagos pagos;

    public Vencimientos(NamedParameterJdbcTemplate db, Pagos pagos) {
        this.db = db;
        this.pagos = pagos;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void cancelarNoAceptados() {
        List<String> vencidos = db.queryForList(
                "update emprendulce.pedidos set estado = 'cancelado' where estado = 'pagado' and aceptar_antes < now() returning codigo",
                Map.of(), String.class);
        for (String codigo : vencidos) {
            log.info("Pedido {} cancelado: la pastelería no lo aceptó a tiempo", codigo);
            pagos.reembolsar(codigo);
        }
    }
}
