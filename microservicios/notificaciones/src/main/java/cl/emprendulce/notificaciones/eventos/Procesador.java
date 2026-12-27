package cl.emprendulce.notificaciones.eventos;

import cl.emprendulce.notificaciones.config.PropiedadesCorreo;
import cl.emprendulce.notificaciones.correo.Brevo;
import cl.emprendulce.notificaciones.correo.Plantillas;
import cl.emprendulce.notificaciones.push.Avisos;
import cl.emprendulce.notificaciones.registro.Bitacora;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Decide qué hacer con cada evento de seguridad que llega desde Usuarios:
 * qué correo mandar (si corresponde) y qué dejar registrado.
 */
@Service
public class Procesador {

    private static final Logger log = LoggerFactory.getLogger(Procesador.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter
            .ofPattern("EEEE d 'de' MMMM, HH:mm", Locale.of("es", "CL"))
            .withZone(ZoneId.of("America/Santiago"));

    private final Plantillas plantillas;
    private final Brevo brevo;
    private final Bitacora bitacora;
    private final PropiedadesCorreo p;
    private final Avisos avisos;

    public Procesador(Plantillas plantillas, Brevo brevo, Bitacora bitacora, PropiedadesCorreo p, Avisos avisos) {
        this.plantillas = plantillas;
        this.brevo = brevo;
        this.bitacora = bitacora;
        this.p = p;
        this.avisos = avisos;
    }

    /** Recibe el evento ya leído del JSON y lo reparte según su tipo. */
    public void procesar(Map<String, Object> ev) throws Exception {
        String tipo = texto(ev, "tipo");
        String usuario = texto(ev, "usuarioId");
        String dispositivo = texto(ev, "dispositivo");

        switch (tipo) {
            // Cuenta nueva: correo 01 de bienvenida
            case "USUARIO_REGISTRADO" -> correo(ev, "01", "01-bienvenida", Map.of(
                    "url_confirmar", p.urlWeb() + "/cuenta"));

            // Pidió código: correo 02 con los 6 números (y cada número por separado para las casillas)
            case "CODIGO_SOLICITADO" -> {
                String codigo = texto(ev, "codigo");
                Map<String, String> d = new HashMap<>();
                d.put("codigo", codigo);
                for (int i = 0; i < 6 && i < codigo.length(); i++) d.put("codigo_" + (i + 1), String.valueOf(codigo.charAt(i)));
                d.put("dispositivo", dispositivo);
                d.put("lugar", "No disponible");
                d.put("fecha", fecha(ev));
                correo(ev, "02", "02-codigo", d);
                bitacora.seguridad(usuario, "codigo_enviado", dispositivo);
            }

            // Pasó el código en un dispositivo: correo 03 "¿Fuiste tú?"
            case "DISPOSITIVO_NUEVO" -> {
                correo(ev, "03", "03-nuevo-ingreso", Map.of(
                        "dispositivo", dispositivo, "lugar", "No disponible", "fecha", fecha(ev)));
                bitacora.seguridad(usuario, "dispositivo_nuevo", dispositivo);
            }

            // Activó los dos pasos: correo 15
            case "DOS_PASOS_ACTIVADA" -> {
                correo(ev, "15", "15-dos-pasos-activada", Map.of(
                        "metodo", "Código por correo", "fecha", fecha(ev)));
                bitacora.seguridad(usuario, "dos_pasos_activada", null);
            }

            // Estos solo se registran, sin correo
            case "DOS_PASOS_DESACTIVADA" -> bitacora.seguridad(usuario, "dos_pasos_desactivada", null);
            case "CODIGO_FALLIDO" -> bitacora.seguridad(usuario, "codigo_fallido", null);
            case "BLOQUEO_15_MIN" -> bitacora.seguridad(usuario, "bloqueo_15_min", null);
            case "SESIONES_CERRADAS" -> bitacora.seguridad(usuario, "sesiones_cerradas", null);

            // Un tipo que no conocemos: se ignora (puede venir de una versión más nueva de Usuarios)
            default -> log.info("Evento {} sin acción en Notificaciones", tipo);
        }
    }

    /**
     * Arma y manda un correo: 1) junta nombre y datos, 2) arma asunto y HTML desde la plantilla,
     * 3) lo envía con Brevo y 4) deja el registro en MongoDB, salga bien o mal.
     */
    private void correo(Map<String, Object> ev, String numero, String plantilla, Map<String, String> extra) throws Exception {
        correo(texto(ev, "correo"), texto(ev, "nombre"), texto(ev, "usuarioId"), numero, plantilla, extra);
    }

    /** Igual que el anterior, pero con el destinatario indicado (los correos de pedidos van a la clienta o a la pastelería). */
    private void correo(String para, String nombre, String usuario, String numero, String plantilla, Map<String, String> extra) throws Exception {
        if (para.isBlank()) {
            log.warn("Evento sin correo, no se manda la plantilla {}", numero);
            return;
        }
        // Solo el primer nombre en el saludo: "Hola, Camila"
        Map<String, String> datos = new HashMap<>(extra);
        datos.put("nombre", nombre.isBlank() ? "" : nombre.split(" ")[0]);

        try {
            Brevo.Envio e = brevo.enviar(para, nombre, plantillas.asunto(numero, datos), plantillas.html(numero, datos));
            bitacora.correo(usuario, para, plantilla, "enviado", e.id());
        } catch (Exception e) {
            // Sin escribir el código ni el correo completo en el log
            log.error("Falló el correo {} para {}: {}", numero, Bitacora.ocultar(para), e.getMessage());
            bitacora.correo(usuario, para, plantilla, "fallido", null);
            throw e;   // el manejo de errores de Kafka lo reintenta
        }
    }

    /**
     * Eventos de pedidos (tema pedidos.eventos, los publica el microservicio de Pedidos):
     * - PEDIDO_PAGADO: correo 05 (confirmación y boleta) a la clienta y 13 (pedido nuevo) a la pastelería.
     * - PEDIDO_LISTO: correo 06 a la clienta (solo retiro).
     * - PEDIDO_ACEPTADO (16), PEDIDO_EN_CAMINO (17), PEDIDO_ENTREGADO (08, para que opine) y PEDIDO_RECHAZADO (18, con el motivo).
     * Avisos al celular de la pastelería:
     * - PEDIDO_PAGADO: "Pedido nuevo".
     * - PEDIDO_POR_VENCER: quedan pocos minutos para aceptarlo.
     * - PEDIDO_VENCIDO: se canceló solo porque no se aceptó; a la clienta le llega el correo 18 con el motivo.
     */
    @SuppressWarnings("unchecked")
    public void procesarPedido(Map<String, Object> ev) throws Exception {
        String tipo = texto(ev, "tipo");
        String codigo = texto(ev, "pedido");
        String quien = "pedido:" + codigo;
        List<Map<String, Object>> items = ev.get("items") instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        boolean despacho = "despacho".equals(texto(ev, "tipo_entrega"));
        String entrega = fecha(texto(ev, "entrega_programada"));

        switch (tipo) {
            case "PEDIDO_PAGADO" -> {
                // 05 a la clienta
                Map<String, String> c = new HashMap<>();
                c.put("pedido", codigo);
                c.put("pasteleria", texto(ev, "pasteleria"));
                c.put("boleta", String.format("%07d", numero(ev.get("boleta"))));
                c.put("medio_pago", "Webpay");
                c.put("fecha", fecha(texto(ev, "fecha")));
                c.put("tipo_entrega", despacho ? "Despacho" : "Retiro en la pastelería");
                c.put("direccion", despacho ? texto(ev, "direccion") : texto(ev, "pasteleria_direccion"));
                c.put("hora", entrega);
                c.put("despacho", pesos(numero(ev.get("despacho"))));
                c.put("total", pesos(numero(ev.get("total"))));
                c.put("items_html", filas(items));
                c.put("url_seguimiento", p.urlWeb() + "/pedido/" + codigo);
                correo(texto(ev, "clienta_correo"), texto(ev, "clienta_nombre"), quien, "05", "05-pedido-confirmado", c);

                // 13 a la pastelería
                Map<String, String> pa = new HashMap<>();
                pa.put("pedido", codigo);
                pa.put("clienta", texto(ev, "clienta_nombre"));
                pa.put("entrega", (despacho ? "Despacho el " : "Retiro el ") + entrega);
                String alergia = texto(ev, "alergia_avisada");
                pa.put("alergia", alergia.isBlank() ? "no avisó alergias" : alergia);
                pa.put("comision", pesos(numero(ev.get("comision"))));
                pa.put("ganancia", pesos(numero(ev.get("subtotal")) - numero(ev.get("comision"))));
                pa.put("items_html", filas(items));
                pa.put("url_pedido", p.urlWeb() + "/panel/pedidos");
                correo(texto(ev, "pasteleria_correo"), texto(ev, "pasteleria_nombre"), quien, "13", "13-pedido-nuevo", pa);

                // Aviso al celular de la pastelería
                avisar(texto(ev, "pasteleria_usuario_id"), "pedido_nuevo", "Pedido nuevo " + codigo,
                        primerNombre(texto(ev, "clienta_nombre")) + " pidió " + productos(items) + " para el " + entrega + ". " + plazo(texto(ev, "aceptar_antes")),
                        "pedido:" + codigo, "pedidos");
            }
            case "PEDIDO_POR_VENCER" -> {
                String min = texto(ev, "minutos").isBlank() ? "5" : texto(ev, "minutos");
                avisar(texto(ev, "pasteleria_usuario_id"), "pedido_por_vencer", "Quedan " + min + " minutos para aceptar " + codigo,
                        "Si no lo aceptas, se cancela solo y se le devuelve la plata a " + primerNombre(texto(ev, "clienta_nombre")) + ".",
                        "pedido:" + codigo, "pedidos");
            }
            case "PEDIDO_VENCIDO" -> {
                avisar(texto(ev, "pasteleria_usuario_id"), "pedido_vencido", "Se canceló " + codigo,
                        "No se aceptó a tiempo y se le devolvió la plata a " + primerNombre(texto(ev, "clienta_nombre")) + ".",
                        "pedido:" + codigo, "pedidos");
                correo(texto(ev, "clienta_correo"), texto(ev, "clienta_nombre"), quien, "18", "18-pedido-rechazado", Map.of(
                        "pedido", codigo, "pasteleria", texto(ev, "pasteleria"),
                        "motivo", "La pastelería no alcanzó a confirmarlo a tiempo. Te devolvimos el total.",
                        "total", pesos(numero(ev.get("total")))));
            }
            case "PEDIDO_LISTO" -> {
                String dir = texto(ev, "pasteleria_direccion");
                correo(texto(ev, "clienta_correo"), texto(ev, "clienta_nombre"), quien, "06", "06-pedido-listo", Map.of(
                        "pedido", codigo, "pasteleria", texto(ev, "pasteleria"), "direccion", dir,
                        "horario", "Lo pediste para el " + entrega,
                        "url_mapa", "https://www.google.com/maps/search/?api=1&query=" + java.net.URLEncoder.encode(dir, java.nio.charset.StandardCharsets.UTF_8)));
            }
            case "PEDIDO_ACEPTADO" -> correo(texto(ev, "clienta_correo"), texto(ev, "clienta_nombre"), quien, "16", "16-pedido-aceptado", Map.of(
                    "pedido", codigo, "pasteleria", texto(ev, "pasteleria"),
                    "entrega", (despacho ? "Despacho el " : "Retiro el ") + entrega,
                    "url_seguimiento", p.urlWeb() + "/pedido/" + codigo));
            case "PEDIDO_EN_CAMINO" -> correo(texto(ev, "clienta_correo"), texto(ev, "clienta_nombre"), quien, "17", "17-pedido-en-camino", Map.of(
                    "pedido", codigo, "pasteleria", texto(ev, "pasteleria"), "direccion", texto(ev, "direccion"), "entrega", entrega,
                    "url_seguimiento", p.urlWeb() + "/pedido/" + codigo));
            // Entregado: el correo 08 invita a opinar (el enlace abre el seguimiento, donde está el formulario)
            case "PEDIDO_ENTREGADO" -> correo(texto(ev, "clienta_correo"), texto(ev, "clienta_nombre"), quien, "08", "08-resena", Map.of(
                    "pasteleria", texto(ev, "pasteleria"), "url_resena", p.urlWeb() + "/pedido/" + codigo + "#opinar"));
            case "PEDIDO_RECHAZADO" -> correo(texto(ev, "clienta_correo"), texto(ev, "clienta_nombre"), quien, "18", "18-pedido-rechazado", Map.of(
                    "pedido", codigo, "pasteleria", texto(ev, "pasteleria"),
                    "motivo", texto(ev, "motivo").isBlank() ? "No indicó un motivo" : texto(ev, "motivo"),
                    "total", pesos(numero(ev.get("total")))));
            default -> log.info("Evento de pedido {} sin correo", tipo);
        }
    }

    /**
     * Eventos de postulaciones (tema postulaciones.eventos, los publica el microservicio de Postulaciones):
     * - POSTULACION_RECIBIDA: correo 10 a la postulante.
     * - POSTULACION_APROBADA: correo 11 (la carta de bienvenida) a la nueva pastelería.
     * - POSTULACION_RECHAZADA: correo 12 con el motivo, y el enlace para volver a postular.
     */
    public void procesarPostulacion(Map<String, Object> ev) throws Exception {
        String tipo = texto(ev, "tipo");
        String quien = "postulacion:" + texto(ev, "postulacion");
        String para = texto(ev, "correo");
        String nombre = texto(ev, "nombre");
        switch (tipo) {
            case "POSTULACION_RECIBIDA" -> correo(para, nombre, quien, "10", "10-postulacion-recibida", Map.of(
                    "numero", texto(ev, "numero"), "pasteleria", texto(ev, "pasteleria"), "comuna", texto(ev, "comuna")));
            case "POSTULACION_APROBADA" -> correo(para, nombre, quien, "11", "11-postulacion-aprobada", Map.of(
                    "pasteleria", texto(ev, "pasteleria"), "producto", texto(ev, "producto"),
                    "url_app", p.urlWeb() + "/panel"));
            case "POSTULACION_RECHAZADA" -> correo(para, nombre, quien, "12", "12-postulacion-rechazada", Map.of(
                    "pasteleria", texto(ev, "pasteleria"), "motivo", texto(ev, "motivo"),
                    "url_postular", p.urlWeb() + "/postula"));
            default -> log.info("Evento de postulación {} sin correo", tipo);
        }
    }

    /**
     * Eventos de producción (tema produccion.eventos, los publica el microservicio de Producción). Solo avisos al celular:
     * - INSUMO_POR_ACABARSE: el stock bajó del mínimo.
     * - RESUMEN_DEL_DIA: a las 8:00, pedidos de hoy y qué insumos faltan.
     */
    @SuppressWarnings("unchecked")
    public void procesarProduccion(Map<String, Object> ev) {
        String tipo = texto(ev, "tipo");
        String usuario = texto(ev, "usuarioId");
        switch (tipo) {
            case "INSUMO_POR_ACABARSE" -> avisar(usuario, "stock_bajo", "Se está acabando: " + texto(ev, "insumo"),
                    "Quedan " + texto(ev, "stock") + " " + texto(ev, "unidad") + ". Súmalo al pedido del proveedor.", "inventario", "inventario");
            case "RESUMEN_DEL_DIA" -> {
                int pedidosHoy = numero(ev.get("pedidosHoy"));
                List<String> bajos = ev.get("insumosBajos") instanceof List<?> l ? (List<String>) l : List.of();
                avisar(usuario, "resumen_dia", tituloResumen(pedidosHoy), cuerpoResumen(numero(ev.get("productosHoy")), bajos), "produccion", "resumen");
            }
            default -> log.info("Evento de producción {} sin aviso", tipo);
        }
    }

    /** "Buenos días, hoy tienes 5 pedidos" (o "1 pedido", o ninguno). */
    static String tituloResumen(int pedidos) {
        return switch (pedidos) {
            case 0 -> "Buenos días, hoy no tienes pedidos para entregar";
            case 1 -> "Buenos días, hoy tienes 1 pedido";
            default -> "Buenos días, hoy tienes " + pedidos + " pedidos";
        };
    }

    /** "Hornear: 3 productos. Por acabarse: Huevos y Manjar." */
    static String cuerpoResumen(int productos, List<String> bajos) {
        StringBuilder sb = new StringBuilder();
        if (productos > 0) sb.append("Hornear: ").append(productos).append(productos == 1 ? " producto." : " productos.");
        if (!bajos.isEmpty()) {
            if (!sb.isEmpty()) sb.append(' ');
            String lista = bajos.size() == 1 ? bajos.get(0)
                    : String.join(", ", bajos.subList(0, bajos.size() - 1)) + " y " + bajos.get(bajos.size() - 1);
            sb.append("Por acabarse: ").append(lista).append('.');
        }
        return sb.isEmpty() ? "Revisa tu producción del día." : sb.toString();
    }

    /** Manda el aviso sin cortar el evento si algo falla (el correo ya salió o sale igual). */
    private void avisar(String usuarioId, String tipo, String titulo, String cuerpo, String enlace, String canal) {
        try {
            avisos.avisar(usuarioId, tipo, titulo, cuerpo, enlace, canal);
        } catch (Exception e) {
            log.error("No se pudo mandar el aviso {}: {}", tipo, e.getMessage());
        }
    }

    /** "Acéptalo antes de las 13:05." con la hora de Chile; sin hora, un texto general. */
    static String plazo(String aceptarAntes) {
        try {
            return "Acéptalo antes de las " + java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.of("America/Santiago"))
                    .format(Instant.parse(aceptarAntes)) + ".";
        } catch (Exception e) {
            return "Acéptalo pronto: si no, se cancela solo.";
        }
    }

    /** "2 productos" o "1 producto", sumando las cantidades. */
    static String productos(List<Map<String, Object>> items) {
        int n = items.stream().mapToInt(i -> numero(i.get("cantidad"))).sum();
        return n == 1 ? "1 producto" : n + " productos";
    }

    /** "Camila Soto" -> "Camila"; sin nombre, "la clienta". */
    static String primerNombre(String nombre) {
        return nombre == null || nombre.isBlank() ? "la clienta" : nombre.trim().split(" ")[0];
    }

    /**
     * Arma las filas de la tabla de productos del correo: "2 x Galletas de avena ... $5.800".
     * Cada texto se escapa aquí, porque esta variable (items_html) se pega sin escapar en la plantilla.
     */
    static String filas(List<Map<String, Object>> items) {
        String estilo = "font-family:Poppins,Arial,sans-serif;font-size:14px;color:#5A3A2E;padding:7px 0;border-top:1px solid #EAD9C8;";
        StringBuilder sb = new StringBuilder();
        for (Map<String, Object> it : items) {
            int cantidad = numero(it.get("cantidad"));
            String nombre = Plantillas.escaparHtml(texto(it, "nombre"));
            String extra = texto(it, "texto").isBlank() ? ""
                    : "<br><span style=\"color:#8A6A5C;font-size:12px\">Escribir \"" + Plantillas.escaparHtml(texto(it, "texto")) + "\"</span>";
            sb.append("<tr><td style=\"").append(estilo).append("\">").append(cantidad).append(" x ").append(nombre).append(extra)
              .append("</td><td align=\"right\" style=\"").append(estilo).append("\">").append(pesos(cantidad * numero(it.get("precio_unitario"))))
              .append("</td></tr>");
        }
        return sb.toString();
    }

    /** Pesos chilenos: 19990 -> "$19.990". */
    static String pesos(int n) {
        return "$" + String.format(Locale.of("es", "CL"), "%,d", n);
    }

    /** Lee un número del evento (0 si no viene). */
    private static int numero(Object o) {
        if (o instanceof Number n) return n.intValue();
        try { return o == null ? 0 : Integer.parseInt(o.toString()); } catch (NumberFormatException e) { return 0; }
    }

    /** Fecha ISO en hora de Chile: "martes 24 de diciembre, 14:00". */
    private static String fecha(String iso) {
        try {
            return FECHA.format(Instant.parse(iso));
        } catch (Exception e) {
            return iso;
        }
    }

    /** Fecha del evento en hora de Chile: "lunes 21 de diciembre, 16:54". */
    private static String fecha(Map<String, Object> ev) {
        try {
            return FECHA.format(Instant.parse(texto(ev, "fecha")));
        } catch (Exception e) {
            return FECHA.format(Instant.now());
        }
    }

    /** Lee un campo del evento como texto ("" si no viene). */
    private static String texto(Map<String, Object> ev, String campo) {
        Object v = ev.get(campo);
        return v == null ? "" : v.toString();
    }
}
