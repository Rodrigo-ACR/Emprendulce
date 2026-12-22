package cl.emprendulce.pedidos.pagos;

import cl.emprendulce.pedidos.comun.ErrorNegocio;
import cl.emprendulce.pedidos.comun.Eventos;
import cl.emprendulce.pedidos.comun.Persona;
import cl.emprendulce.pedidos.pedidos.Pedidos;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pagos de pedidos con Webpay. Nunca guarda datos de la tarjeta: solo el token de Transbank.
 * Al aprobarse, el trigger de la base revisa que el monto calce, pone la boleta y deja el pedido pagado.
 */
@Service
public class Pagos {

    private static final Logger log = LoggerFactory.getLogger(Pagos.class);
    private final NamedParameterJdbcTemplate db;
    private final Webpay webpay;
    private final Pedidos pedidos;
    private final Eventos eventos;
    private final String apiPublica;

    public Pagos(NamedParameterJdbcTemplate db, Webpay webpay, Pedidos pedidos, Eventos eventos,
                 @Value("${emprendulce.api-publica}") String apiPublica) {
        this.db = db;
        this.webpay = webpay;
        this.pedidos = pedidos;
        this.eventos = eventos;
        this.apiPublica = apiPublica;
    }

    /**
     * Inicia el pago de un pedido propio y pendiente:
     * crea la transacción en Webpay y guarda el pago como "iniciado".
     */
    @Transactional
    public Webpay.Inicio iniciar(Persona p, String codigo) {
        var filas = db.queryForList("""
                select id, total, estado::text estado from emprendulce.pedidos where codigo = :c and clienta_id = :u for update""",
                new MapSqlParameterSource("c", codigo).addValue("u", p.id()));
        if (filas.isEmpty()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese pedido no existe.");
        if (!"pendiente_pago".equals(filas.get(0).get("estado"))) throw new ErrorNegocio(HttpStatus.CONFLICT, "Ese pedido ya fue pagado o cancelado.");
        int total = ((Number) filas.get(0).get("total")).intValue();
        // Si un pago anterior está "por_confirmar" (Transbank no respondió), no se deja pagar de nuevo
        // hasta saber cómo quedó: podría estar cobrado
        Integer porConfirmar = db.queryForObject("select count(*) from emprendulce.pagos where pedido_id = :pe and estado = 'por_confirmar'",
                Map.of("pe", filas.get(0).get("id")), Integer.class);
        if (porConfirmar != null && porConfirmar > 0) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Estamos confirmando tu pago anterior con el banco. Espera unos minutos antes de intentar de nuevo.");
        }
        // Si quedó abierto un pago anterior (otra pestaña), se invalida: si después lo completan,
        // terminar lo rechaza sin confirmarlo y Transbank lo reversa solo (hallazgo 1 de la auditoría).
        db.update("update emprendulce.pagos set estado = 'rechazado' where pedido_id = :pe and estado = 'iniciado'",
                Map.of("pe", filas.get(0).get("id")));
        Webpay.Inicio inicio = webpay.crear(codigo, codigo.replace("ED-", "s"), total, apiPublica + "/api/pagos/webpay/retorno");
        db.update("insert into emprendulce.pagos (pedido_id, proveedor, token_proveedor, estado, monto) values (:pe, 'webpay', :t, 'iniciado', :m)",
                new MapSqlParameterSource("pe", filas.get(0).get("id")).addValue("t", inicio.token()).addValue("m", total));
        return inicio;
    }

    /** Resultado para la web: código del pedido y cómo terminó (aprobado, rechazado, anulado, por_confirmar). */
    public record Fin(String codigo, String resultado) {}

    /**
     * Termina un pago a partir del token (hallazgos 1 y 2 de la auditoría):
     * 1. Bloquea el pago Y su pedido: dos pestañas que vuelven al mismo tiempo pasan de a una.
     * 2. Si el pago ya terminó, responde lo mismo de antes (no hace nada dos veces).
     * 3. Si el pedido ya no espera pago (se pagó en otra pestaña o se canceló), rechaza este pago
     *    SIN confirmarlo: Transbank reversa solo lo que no se confirma, así no hay doble cobro.
     * 4. Confirma con Transbank. Si Transbank no responde (corte de red), el pago queda "por_confirmar"
     *    y la tarea Conciliacion consulta después cómo quedó; nunca se da por rechazado a ciegas.
     * 5. Autorizado y con el monto correcto: aprobado (el trigger deja el pedido pagado y la boleta).
     */
    @Transactional
    public Fin terminar(String token, boolean aprobarSimulado) {
        var filas = db.queryForList("""
                select g.id, g.monto, g.estado::text estado, pe.codigo, pe.estado::text estado_pedido
                from emprendulce.pagos g join emprendulce.pedidos pe on pe.id = g.pedido_id
                where g.token_proveedor = :t for update of g, pe""", Map.of("t", token));
        if (filas.isEmpty()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese pago no existe.");
        var g = filas.get(0);
        String codigo = (String) g.get("codigo");
        String estado = (String) g.get("estado");
        if (!"iniciado".equals(estado)) return new Fin(codigo, resultadoDe(estado));

        // 3. El pedido ya no espera pago: este pago no se confirma
        if (!"pendiente_pago".equals(g.get("estado_pedido"))) {
            marcar(g.get("id"), "rechazado", "El pedido ya no esperaba pago (otra pestaña o cancelado)");
            return new Fin(codigo, "rechazado");
        }

        // 4. Confirmar con Transbank
        int monto = ((Number) g.get("monto")).intValue();
        Webpay.Resultado r;
        try {
            r = webpay.confirmar(token, aprobarSimulado, monto, codigo);
        } catch (Exception e) {
            log.error("Webpay no respondió al confirmar el pago del pedido {}: {}", codigo, e.getMessage());
            db.update("""
                    update emprendulce.pagos set estado = 'por_confirmar', ultimo_error = left(:err, 300),
                           revisar_en = now() + interval '1 minute' where id = :id""",
                    new MapSqlParameterSource("err", String.valueOf(e.getMessage())).addValue("id", g.get("id")));
            return new Fin(codigo, "por_confirmar");
        }
        // 5. Aprobado solo si Transbank autorizó, por el monto y el pedido correctos
        boolean ok = r.aprobado() && r.monto() == monto && codigo.equals(r.ordenCompra());
        marcar(g.get("id"), ok ? "aprobado" : "rechazado", null);
        if (ok) eventos.publicar("PEDIDO_PAGADO", codigo, pedidos.datosCorreo(codigo));
        return new Fin(codigo, ok ? "aprobado" : "rechazado");
    }

    /** Lo que ve la web según el estado guardado del pago. */
    static String resultadoDe(String estado) {
        return switch (estado) {
            case "aprobado", "reembolso_pendiente", "reembolsado" -> "aprobado";
            case "por_confirmar" -> "por_confirmar";
            default -> "rechazado";
        };
    }

    /** Cambia el estado de un pago y guarda el motivo (si hay). */
    private void marcar(Object id, String estado, String motivo) {
        db.update("update emprendulce.pagos set estado = cast(:e as emprendulce.estado_pago), ultimo_error = :m, revisar_en = null where id = :id",
                new MapSqlParameterSource("e", estado).addValue("m", motivo).addValue("id", id));
    }

    /**
     * Revisa un pago "por_confirmar" preguntándole a Transbank cómo quedó (lo llama la tarea Conciliacion).
     * - AUTHORIZED: si el pedido sigue esperando pago, se aprueba; si no (se canceló entre medio), se devuelve la plata.
     * - INITIALIZED: la confirmación nunca llegó; se intenta confirmar de nuevo (solo si el pedido espera pago).
     * - FAILED, REVERSED, NULLIFIED u otro: rechazado.
     * - Si Transbank sigue sin responder: se reintenta más tarde, cada vez con más espera.
     */
    @Transactional
    public void conciliar(Object pagoId) {
        var filas = db.queryForList("""
                select g.id, g.token_proveedor, g.monto, g.intentos, pe.codigo, pe.estado::text estado_pedido
                from emprendulce.pagos g join emprendulce.pedidos pe on pe.id = g.pedido_id
                where g.id = :id and g.estado = 'por_confirmar' for update of g, pe skip locked""", Map.of("id", pagoId));
        if (filas.isEmpty()) return;
        var g = filas.get(0);
        String codigo = (String) g.get("codigo");
        String token = (String) g.get("token_proveedor");
        int monto = ((Number) g.get("monto")).intValue();
        boolean esperaPago = "pendiente_pago".equals(g.get("estado_pedido"));
        try {
            Webpay.Estado e = webpay.estado(token);
            Webpay.Resultado r = e.resultado();
            if ("INITIALIZED".equals(e.status()) && esperaPago) r = webpay.confirmar(token, false, monto, codigo);
            boolean autorizado = r.aprobado() && r.monto() == monto && codigo.equals(r.ordenCompra());
            if (autorizado && esperaPago) {
                marcar(g.get("id"), "aprobado", null);
                eventos.publicar("PEDIDO_PAGADO", codigo, pedidos.datosCorreo(codigo));
                log.info("Pago del pedido {} confirmado después: aprobado", codigo);
            } else if (autorizado) {
                // Se cobró, pero el pedido ya no espera pago: hay que devolver la plata
                marcar(g.get("id"), "reembolso_pendiente", "Cobrado con el pedido ya cancelado o pagado");
                db.update("update emprendulce.pagos set revisar_en = now() where id = :id", Map.of("id", g.get("id")));
                log.warn("Pago del pedido {} autorizado con el pedido ya no pendiente: queda para reembolso", codigo);
            } else {
                marcar(g.get("id"), "rechazado", "Transbank: " + e.status());
                log.info("Pago del pedido {} confirmado después: rechazado ({})", codigo, e.status());
            }
        } catch (Exception ex) {
            reintentarMasTarde(g.get("id"), ((Number) g.get("intentos")).intValue(), ex);
            log.warn("Transbank sigue sin responder por el pago del pedido {}: {}", codigo, ex.getMessage());
        }
    }

    /** La clienta abandonó el pago en Webpay (botón Anular): se marca rechazado. */
    @Transactional
    public Fin anular(String token) {
        var filas = db.queryForList("""
                select g.id, pe.codigo from emprendulce.pagos g join emprendulce.pedidos pe on pe.id = g.pedido_id
                where g.token_proveedor = :t and g.estado = 'iniciado'""", Map.of("t", token));
        if (filas.isEmpty()) return new Fin(null, "anulado");
        db.update("update emprendulce.pagos set estado = 'rechazado' where id = :id", Map.of("id", filas.get(0).get("id")));
        return new Fin((String) filas.get(0).get("codigo"), "anulado");
    }

    /** Página de pago simulado: solo la dueña del pedido puede aprobar o rechazar su pago de prueba. */
    public Fin simulado(Persona p, String token, boolean aprobar) {
        if (!webpay.simulado() || !token.startsWith("sim-")) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese pago no existe.");
        Integer n = db.queryForObject("""
                select count(*) from emprendulce.pagos g join emprendulce.pedidos pe on pe.id = g.pedido_id
                where g.token_proveedor = :t and pe.clienta_id = :u""", new MapSqlParameterSource("t", token).addValue("u", p.id()), Integer.class);
        if (n == null || n == 0) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese pago no existe.");
        return terminar(token, aprobar);
    }

    /** Datos del pago simulado para mostrarlos en la página de prueba (monto y pedido). */
    public Map<String, Object> verSimulado(Persona p, String token) {
        List<Map<String, Object>> f = db.queryForList("""
                select pe.codigo, g.monto, pa.nombre pasteleria from emprendulce.pagos g join emprendulce.pedidos pe on pe.id = g.pedido_id
                join emprendulce.pastelerias pa on pa.id = pe.pasteleria_id
                where g.token_proveedor = :t and pe.clienta_id = :u and g.estado = 'iniciado'""",
                new MapSqlParameterSource("t", token).addValue("u", p.id()));
        if (f.isEmpty()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese pago no existe o ya terminó.");
        return f.get(0);
    }

    /**
     * Reembolso cuando la pastelería rechaza o el pedido vence sin aceptar (hallazgo 2 de la auditoría).
     * Primero deja cada pago aprobado como "reembolso_pendiente" y después intenta devolver la plata.
     * Si Transbank falla, queda pendiente y la tarea Conciliacion lo reintenta: nunca se pierde.
     */
    @Transactional
    public void reembolsar(String codigo) {
        db.update("""
                update emprendulce.pagos g set estado = 'reembolso_pendiente', revisar_en = now()
                from emprendulce.pedidos pe where pe.id = g.pedido_id and pe.codigo = :c and g.estado = 'aprobado'""",
                Map.of("c", codigo));
        List<Object> ids = db.queryForList("""
                select g.id from emprendulce.pagos g join emprendulce.pedidos pe on pe.id = g.pedido_id
                where pe.codigo = :c and g.estado = 'reembolso_pendiente'""", Map.of("c", codigo), Object.class);
        for (Object id : ids) devolver(id);
    }

    /**
     * Intenta devolver la plata de un pago "reembolso_pendiente".
     * Bien: queda "reembolsado" y avisa por Kafka (correo a la clienta). Mal: se reintenta más tarde.
     */
    @Transactional
    public void devolver(Object pagoId) {
        var filas = db.queryForList("""
                select g.id, g.token_proveedor, g.monto, g.intentos, pe.codigo
                from emprendulce.pagos g join emprendulce.pedidos pe on pe.id = g.pedido_id
                where g.id = :id and g.estado = 'reembolso_pendiente' for update of g skip locked""", Map.of("id", pagoId));
        if (filas.isEmpty()) return;
        var g = filas.get(0);
        String codigo = (String) g.get("codigo");
        try {
            webpay.reembolsar((String) g.get("token_proveedor"), ((Number) g.get("monto")).intValue());
            marcar(g.get("id"), "reembolsado", null);
            eventos.publicar("PEDIDO_REEMBOLSADO", codigo, Map.of("monto", g.get("monto")));
        } catch (Exception e) {
            reintentarMasTarde(g.get("id"), ((Number) g.get("intentos")).intValue(), e);
            log.error("No se pudo reembolsar el pedido {} (se reintentará): {}", codigo, e.getMessage());
        }
    }

    /**
     * Anota el error y agenda el próximo intento: 1, 2, 4, 8... minutos, hasta 1 hora como máximo.
     * Después de 24 intentos queda sin fecha: lo tiene que revisar el admin (se avisa en el log).
     */
    private void reintentarMasTarde(Object id, int intentos, Exception e) {
        int n = intentos + 1;
        long minutos = Math.min(60, 1L << Math.min(n - 1, 6));
        db.update("""
                update emprendulce.pagos set intentos = :n, ultimo_error = left(:err, 300),
                       revisar_en = case when :n >= 24 then null else now() + make_interval(mins => :min) end
                where id = :id""",
                new MapSqlParameterSource("n", n).addValue("err", String.valueOf(e.getMessage()))
                        .addValue("min", (int) minutos).addValue("id", id));
        if (n >= 24) log.error("El pago {} lleva 24 intentos sin resolverse: revisarlo a mano en Transbank", id);
    }
}
