package cl.emprendulce.pedidos.pagos;

import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Conexión con Webpay Plus (Transbank), API REST v1.2.
 * - modo "simulado": no sale a internet; el token empieza con "sim-" y la web muestra una página de prueba.
 * - modo "integracion": llama al ambiente de pruebas real de Transbank (se paga con tarjetas de prueba).
 * - modo "produccion": cobra de verdad. Exige el código de comercio y la llave propios (no los de prueba).
 * Con ENTORNO=produccion el servicio NO arranca en otro modo: así nunca queda publicado
 * un pago simulado que cualquiera puede aprobar.
 * La llave nunca se escribe en los logs.
 */
@Component
public class Webpay {

    private static final String RUTA = "/rswebpaytransaction/api/webpay/v1.2/transactions";
    private final RestClient cliente;
    private final String modo;
    private final String urlWeb;

    /** Código de comercio público que Transbank publica para pruebas: nunca sirve para cobrar. */
    static final String CODIGO_PRUEBA = "597055555532";
    static final String LLAVE_PRUEBA = "579B532A7440BB0C9079DED94D31EA1615BACEB56610332264630D42D0A36B1C";

    public Webpay(RestClient.Builder builder,
                  @Value("${emprendulce.webpay.modo}") String modo,
                  @Value("${emprendulce.webpay.codigo-comercio}") String codigo,
                  @Value("${emprendulce.webpay.llave}") String llave,
                  @Value("${emprendulce.web}") String urlWeb,
                  @Value("${emprendulce.entorno}") String entorno) {
        // Esta parte revisa la combinación de modo y entorno antes de arrancar
        if (!java.util.List.of("simulado", "integracion", "produccion").contains(modo)) {
            throw new IllegalStateException("WEBPAY_MODO tiene que ser simulado, integracion o produccion (llegó: " + modo + ")");
        }
        if ("produccion".equals(entorno) && !"produccion".equals(modo)) {
            throw new IllegalStateException("ENTORNO=produccion exige WEBPAY_MODO=produccion: no se publica con pagos de prueba");
        }
        if ("produccion".equals(modo) && (codigo == null || codigo.isBlank() || CODIGO_PRUEBA.equals(codigo)
                || llave == null || llave.isBlank() || LLAVE_PRUEBA.equalsIgnoreCase(llave))) {
            throw new IllegalStateException("WEBPAY_MODO=produccion necesita WEBPAY_CODIGO y WEBPAY_LLAVE propios de Transbank");
        }
        // En esta parte elige a qué Transbank llamar según el modo
        String url = "produccion".equals(modo) ? "https://webpay3g.transbank.cl" : "https://webpay3gint.transbank.cl";
        this.modo = modo;
        this.urlWeb = urlWeb;
        // Las dos cabeceras que pide Transbank en cada llamada
        this.cliente = builder.baseUrl(url)
                .defaultHeader("Tbk-Api-Key-Id", codigo)
                .defaultHeader("Tbk-Api-Key-Secret", llave)
                .build();
    }

    public boolean simulado() { return "simulado".equals(modo); }

    /** Transacción creada: el token y la dirección del formulario de pago. */
    public record Inicio(String token, String url) {}

    /** Resultado de confirmar: si quedó autorizada, el monto y el código de autorización. */
    public record Resultado(boolean aprobado, int monto, String autorizacion, String ordenCompra) {}

    /** Crea la transacción. buyOrder = código del pedido; returnUrl = a dónde vuelve el navegador. */
    public Inicio crear(String buyOrder, String sesion, int monto, String returnUrl) {
        if (simulado()) return new Inicio("sim-" + UUID.randomUUID(), urlWeb + "/pago/simulado");
        Map<?, ?> r = cliente.post().uri(RUTA)
                .body(Map.of("buy_order", buyOrder, "session_id", sesion, "amount", monto, "return_url", returnUrl))
                .retrieve().body(Map.class);
        return new Inicio(String.valueOf(r.get("token")), String.valueOf(r.get("url")));
    }

    /**
     * Confirma (commit) la transacción con Transbank. Solo cuenta como aprobada si
     * status es AUTHORIZED y response_code es 0, tal como pide Transbank.
     * En modo simulado, el resultado lo decide el botón de la página de prueba.
     */
    public Resultado confirmar(String token, boolean aprobarSimulado, int montoEsperado, String orden) {
        if (simulado()) return new Resultado(aprobarSimulado, montoEsperado, aprobarSimulado ? "SIM" + token.substring(4, 10) : null, orden);
        Map<?, ?> r = cliente.put().uri(RUTA + "/{token}", token).retrieve().body(Map.class);
        boolean ok = "AUTHORIZED".equals(r.get("status")) && Integer.valueOf(0).equals(numero(r.get("response_code")));
        return new Resultado(ok, numero(r.get("amount")), r.get("authorization_code") == null ? null : r.get("authorization_code").toString(),
                String.valueOf(r.get("buy_order")));
    }

    /**
     * Consulta en Transbank cómo quedó una transacción (por si la confirmación no respondió).
     * Devuelve el status de Transbank: INITIALIZED (nunca se confirmó), AUTHORIZED, FAILED, REVERSED, NULLIFIED...
     * y el resultado como en confirmar.
     */
    public record Estado(String status, Resultado resultado) {}

    public Estado estado(String token) {
        if (simulado() || token.startsWith("sim-")) return new Estado("FAILED", new Resultado(false, 0, null, null));
        Map<?, ?> r = cliente.get().uri(RUTA + "/{token}", token).retrieve().body(Map.class);
        String status = String.valueOf(r.get("status"));
        boolean ok = "AUTHORIZED".equals(status) && Integer.valueOf(0).equals(numero(r.get("response_code")));
        return new Estado(status, new Resultado(ok, numero(r.get("amount")) == null ? 0 : numero(r.get("amount")),
                r.get("authorization_code") == null ? null : r.get("authorization_code").toString(), String.valueOf(r.get("buy_order"))));
    }

    /** Devuelve la plata (reembolso total). En simulado no hace nada. */
    public void reembolsar(String token, int monto) {
        if (simulado() || token.startsWith("sim-")) return;
        cliente.post().uri(RUTA + "/{token}/refunds", token).body(Map.of("amount", monto)).retrieve().toBodilessEntity();
    }

    private static Integer numero(Object o) {
        return o instanceof Number n ? n.intValue() : o == null ? null : Integer.valueOf(o.toString());
    }
}
