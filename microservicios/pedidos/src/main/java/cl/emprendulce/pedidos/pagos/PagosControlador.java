package cl.emprendulce.pedidos.pagos;

import cl.emprendulce.pedidos.comun.Persona;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/pagos")
public class PagosControlador {

    private final Pagos pagos;
    private final String web;

    public PagosControlador(Pagos pagos, @Value("${emprendulce.web}") String web) {
        this.pagos = pagos;
        this.web = web;
    }

    public record Pedir(String pedido) {}

    /** Inicia el pago de mi pedido: devuelve el token y la dirección del formulario de Webpay. */
    @PostMapping
    public Webpay.Inicio iniciar(@RequestAttribute(Persona.ATRIBUTO) Persona p, @RequestBody Pedir b) {
        return pagos.iniciar(p, b.pedido());
    }

    /**
     * Aquí vuelve el navegador desde Webpay (GET o POST, según el caso):
     * - token_ws: pago terminado (aprobado o rechazado) -> se confirma con Transbank;
     * - TBK_TOKEN sin token_ws: la clienta anuló o se le acabó el tiempo.
     * Al final se envía a la clienta a la página de seguimiento con el resultado.
     */
    @RequestMapping(value = "/webpay/retorno", method = {RequestMethod.GET, RequestMethod.POST})
    public void retorno(@RequestParam(name = "token_ws", required = false) String tokenWs,
                        @RequestParam(name = "TBK_TOKEN", required = false) String tbkToken,
                        HttpServletResponse resp) throws IOException {
        Pagos.Fin fin;
        if (tokenWs != null && tokenWs.matches("[A-Za-z0-9-]{10,80}")) fin = pagos.terminar(tokenWs, false);
        else if (tbkToken != null && tbkToken.matches("[A-Za-z0-9-]{10,80}")) fin = pagos.anular(tbkToken);
        else fin = new Pagos.Fin(null, "anulado");
        String destino = fin.codigo() == null ? web + "/carrito?pago=anulado"
                : web + "/pedido/" + URLEncoder.encode(fin.codigo(), StandardCharsets.UTF_8) + "?pago=" + fin.resultado();
        resp.setStatus(303);
        resp.setHeader("Location", destino);
    }

    /** Modo simulado: datos para la página de prueba. */
    @GetMapping("/simulado/{token}")
    public Map<String, Object> verSimulado(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String token) {
        return pagos.verSimulado(p, token);
    }

    public record Decision(boolean aprobar) {}

    /** Modo simulado: la clienta toca "Aprobar" o "Rechazar". */
    @PostMapping("/simulado/{token}")
    public Pagos.Fin simulado(@RequestAttribute(Persona.ATRIBUTO) Persona p, @PathVariable String token, @RequestBody Decision d) {
        return pagos.simulado(p, token, d.aprobar());
    }
}
