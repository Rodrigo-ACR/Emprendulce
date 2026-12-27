package cl.emprendulce.pedidos.pedidos;

import cl.emprendulce.pedidos.comun.ErrorNegocio;
import cl.emprendulce.pedidos.comun.Eventos;
import cl.emprendulce.pedidos.comun.Persona;
import cl.emprendulce.pedidos.pedidos.Formularios.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pedidos: crear (clienta), ver los míos y el detalle, y el tablero de la pastelería.
 * Los totales los calcula el trigger de la base con los precios guardados, nunca la web.
 */
@Service
public class Pedidos {

    /** Qué cambio de estado puede hacer la pastelería desde cada estado. */
    static final Map<String, Set<String>> PASOS = Map.of(
            "pagado", Set.of("aceptado", "cancelado"),
            "aceptado", Set.of("preparando"),
            "preparando", Set.of("listo"),
            "listo", Set.of("en_camino", "entregado"),
            "en_camino", Set.of("entregado"));

    private final NamedParameterJdbcTemplate db;
    private final Eventos eventos;
    private final cl.emprendulce.pedidos.comun.Cifrado cifrado;   // las direcciones de las clientas van cifradas

    public Pedidos(NamedParameterJdbcTemplate db, Eventos eventos, cl.emprendulce.pedidos.comun.Cifrado cifrado) {
        this.cifrado = cifrado;
        this.db = db;
        this.eventos = eventos;
    }

    public record Creado(String id, String codigo, int total) {}

    /**
     * Revisa que la pastelería reciba el pedido para ese día (hora de Chile):
     * 1. Que no esté pausada.
     * 2. Que ese día no esté dentro de un período cerrado (vacaciones, feriado).
     * 3. Si tiene horarios, que ese día de la semana atienda.
     */
    private void revisarDisponibilidad(UUID pasteleria, OffsetDateTime entrega) {
        var p = new MapSqlParameterSource("pa", pasteleria)
                .addValue("dia", entrega.atZoneSameInstant(java.time.ZoneId.of("America/Santiago")).toLocalDate());
        // 1. Pausada
        Boolean pausada = db.queryForObject("select pausada from catalogo.pastelerias where id = :pa", p, Boolean.class);
        if (Boolean.TRUE.equals(pausada)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Esta pastelería no está recibiendo pedidos por ahora.");
        }
        // 2. Período cerrado
        List<String> motivos = db.queryForList("""
                select coalesce(motivo, '') from catalogo.dias_cerrados
                where pasteleria_id = :pa and :dia between desde and hasta limit 1""", p, String.class);
        if (!motivos.isEmpty()) {
            String m = motivos.get(0).isEmpty() ? "" : " (" + motivos.get(0) + ")";
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La pastelería está cerrada ese día" + m + ". Elige otra fecha.");
        }
        // 3. Día de la semana (0 domingo ... 6 sábado, como en la base)
        int dia = ((LocalDate) p.getValue("dia")).getDayOfWeek().getValue() % 7;
        Integer conHorario = db.queryForObject("select count(*) from catalogo.horarios where pasteleria_id = :pa", p, Integer.class);
        Integer eseDia = db.queryForObject("select count(*) from catalogo.horarios where pasteleria_id = :pa and dia = :d",
                new MapSqlParameterSource("pa", pasteleria).addValue("d", dia), Integer.class);
        if (conHorario != null && conHorario > 0 && (eseDia == null || eseDia == 0)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La pastelería no atiende ese día de la semana. Elige otra fecha.");
        }
    }

    /** Fila de un tamaño con su producto, para revisar el carrito contra la base. */
    private record Linea(UUID tamano, UUID producto, UUID pasteleria, String nombre, int precio, int diasAnticipo) {}

    /**
     * Crea un pedido "pendiente de pago":
     * 1. Busca cada tamaño en la base (producto visible, pastelería activa) y toma SU precio.
     * 2. Revisa que todo sea de una misma pastelería y que la fecha respete la anticipación.
     * 3. Para despacho, usa una dirección guardada de la clienta o guarda la nueva.
     * 4. Inserta el pedido y sus líneas; el trigger calcula subtotal, despacho, comisión y total.
     */
    @Transactional
    public Creado crear(Persona p, NuevoPedido f) {
        marcarAutor(p);
        // 1. Precios y productos desde la base
        List<UUID> ids = f.items().stream().map(Item::tamanoId).distinct().toList();
        if (ids.size() != f.items().size()) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Hay un producto repetido en el carrito.");
        Map<UUID, Linea> lineas = new HashMap<>();
        db.query("""
                select t.id tamano, pr.id producto, pr.pasteleria_id, pr.nombre || ', ' || t.nombre nombre, t.precio, pr.dias_anticipo
                from catalogo.tamanos_producto t
                join catalogo.productos pr on pr.id = t.producto_id and pr.visible and pr.eliminado_en is null
                join catalogo.pastelerias pa on pa.id = pr.pasteleria_id and pa.estado = 'activa'
                where t.id in (:ids)""", new MapSqlParameterSource("ids", ids),
                r -> { lineas.put(r.getObject("tamano", UUID.class), new Linea(r.getObject("tamano", UUID.class),
                        r.getObject("producto", UUID.class), r.getObject("pasteleria_id", UUID.class), r.getString("nombre"),
                        r.getInt("precio"), r.getInt("dias_anticipo"))); });
        if (lineas.size() != ids.size()) throw new ErrorNegocio(HttpStatus.CONFLICT, "Uno de los productos ya no está disponible. Revisa tu carrito.");

        // 2. Una sola pastelería y fecha válida
        Set<UUID> pastelerias = new HashSet<>();
        lineas.values().forEach(l -> pastelerias.add(l.pasteleria()));
        if (pastelerias.size() > 1) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Cada pedido es de una sola pastelería.");
        UUID pasteleria = pastelerias.iterator().next();
        // Una pastelería no se puede comprar a sí misma
        if (pasteleria.equals(p.pasteleriaId())) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "No puedes comprarle a tu propia pastelería.");
        int anticipo = lineas.values().stream().mapToInt(Linea::diasAnticipo).max().orElse(0);
        OffsetDateTime ahora = OffsetDateTime.now();
        OffsetDateTime minimo = anticipo > 0 ? ahora.plusDays(anticipo) : ahora.plusHours(2);
        if (f.entrega().isBefore(minimo)) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, anticipo > 0
                    ? "Este pedido se hace con " + anticipo + " días de anticipación." : "Elige una hora desde 2 horas más.");
        }
        if (f.entrega().isAfter(ahora.plusDays(30))) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Puedes pedir hasta con 30 días de anticipación.");
        revisarDisponibilidad(pasteleria, f.entrega());

        // 3. Dirección (solo despacho)
        UUID direccion = null;
        if ("despacho".equals(f.tipoEntrega())) {
            direccion = resolverDireccion(p, f);
            revisarRadio(direccion, pasteleria);
        }

        // 4. Pedido y líneas
        Map<String, Object> creado = db.queryForMap("""
                insert into pedidos.pedidos (clienta_id, pasteleria_id, tipo_entrega, direccion_id, entrega_programada, nota, alergia_avisada)
                values (:clienta, :pasteleria, cast(:tipo as pedidos.tipo_entrega), :dir, :entrega, :nota, :alergia)
                returning id, codigo""",
                new MapSqlParameterSource("clienta", p.id()).addValue("pasteleria", pasteleria).addValue("tipo", f.tipoEntrega())
                        .addValue("dir", direccion).addValue("entrega", f.entrega()).addValue("nota", limpiar(f.nota()))
                        .addValue("alergia", limpiar(f.alergia())));
        UUID pedido = (UUID) creado.get("id");
        for (Item it : f.items()) {
            Linea l = lineas.get(it.tamanoId());
            String texto = limpiar(it.textoTorta());
            db.update("""
                    insert into pedidos.pedido_items (pedido_id, producto_id, tamano_id, nombre, cantidad, precio_unitario, personalizacion)
                    values (:pedido, :producto, :tamano, :nombre, :cantidad, :precio, cast(:pers as jsonb))""",
                    new MapSqlParameterSource("pedido", pedido).addValue("producto", l.producto()).addValue("tamano", l.tamano())
                            .addValue("nombre", l.nombre()).addValue("cantidad", it.cantidad()).addValue("precio", l.precio())
                            .addValue("pers", texto == null ? null : "{\"texto\":" + jsonTexto(texto) + "}"));
        }
        Integer total = db.queryForObject("select total from pedidos.pedidos where id = :id", Map.of("id", pedido), Integer.class);
        return new Creado(pedido.toString(), (String) creado.get("codigo"), total == null ? 0 : total);
    }

    /** Usa una dirección guardada (si es de la clienta) o guarda la nueva. */
    private UUID resolverDireccion(Persona p, NuevoPedido f) {
        if (f.direccionId() != null) {
            // Tiene que ser suya y no estar borrada (en "Mis datos" borrar una dirección la esconde)
            Integer n = db.queryForObject("select count(*) from usuarios.direcciones where id = :id and usuario_id = :u and eliminado_en is null",
                    new MapSqlParameterSource("id", f.direccionId()).addValue("u", p.id()), Integer.class);
            if (n == null || n == 0) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Esa dirección no es tuya.");
            return f.direccionId();
        }
        DireccionNueva d = f.direccionNueva();
        if (d == null) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Escribe la dirección de despacho.");
        return db.queryForObject("""
                insert into usuarios.direcciones (usuario_id, calle, numero, depto, comuna, referencia)
                values (:u, :calle, :numero, :depto, :comuna, :ref) returning id""",
                // Calle, número, depto y referencia se guardan cifrados (la comuna no)
                new MapSqlParameterSource("u", p.id()).addValue("calle", cifrado.cifrar(limpiar(d.calle())))
                        .addValue("numero", cifrado.cifrar(limpiar(d.numero()))).addValue("depto", cifrado.cifrar(limpiar(d.depto())))
                        .addValue("comuna", limpiar(d.comuna())).addValue("ref", cifrado.cifrar(limpiar(d.referencia()))),
                UUID.class);
    }

    /**
     * Revisa en el servidor que la dirección quede dentro del radio de despacho de la pastelería
     * (la web también lo muestra, pero no se confía en ella). Si a la dirección le falta el punto
     * en el mapa no se puede medir, y se deja pasar: la pastelería igual ve la dirección antes de aceptar.
     */
    void revisarRadio(UUID direccion, UUID pasteleria) {
        var r = db.queryForMap("""
                select round((ST_Distance(d.ubicacion, pa.ubicacion) / 1000)::numeric, 1) km, pa.radio_despacho_km radio
                from usuarios.direcciones d, catalogo.pastelerias pa where d.id = :d and pa.id = :pa""",
                new MapSqlParameterSource("d", direccion).addValue("pa", pasteleria));
        if (r.get("km") == null || r.get("radio") == null) return;
        double km = ((Number) r.get("km")).doubleValue();
        double radio = ((Number) r.get("radio")).doubleValue();
        if (km > radio) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Tu dirección está a " + r.get("km") + " km y esta pastelería despacha hasta "
                    + r.get("radio") + " km. Elige retiro en tienda u otra dirección.");
        }
    }

    /** Las direcciones guardadas de la clienta (para elegir en el pago), sin las borradas y la principal primero. */
    public List<Map<String, Object>> misDirecciones(Persona p) {
        List<Map<String, Object>> lista = db.queryForList("""
                select id, alias, calle, numero, depto, comuna from usuarios.direcciones
                where usuario_id = :u and eliminado_en is null order by principal desc, creado_en desc limit 10""", Map.of("u", p.id()));
        // Se descifran antes de mandarlas a la web
        for (Map<String, Object> d : lista) for (String k : List.of("calle", "numero", "depto")) d.put(k, cifrado.descifrar((String) d.get(k)));
        return lista;
    }

    /** Mis pedidos (los últimos 30), sin los que nunca se pagaron. */
    public List<Map<String, Object>> mios(Persona p) {
        return db.queryForList("""
                select pe.codigo, pe.estado::text estado, pe.total, pe.entrega_programada, pe.creado_en, pa.nombre pasteleria, pa.slug,
                       (select count(*) from pedidos.pedido_items i where i.pedido_id = pe.id) productos,
                       exists (select 1 from catalogo.resenas r where r.pedido_id = pe.id) resenado
                from pedidos.pedidos pe join catalogo.pastelerias pa on pa.id = pe.pasteleria_id
                where pe.clienta_id = :u and pe.estado <> 'pendiente_pago' order by pe.creado_en desc limit 30""", Map.of("u", p.id()));
    }

    /** Detalle de un pedido. Lo puede ver la clienta que lo hizo o la pastelería que lo recibe. */
    public Map<String, Object> detalle(Persona p, String codigo) {
        var filas = db.queryForList("""
                select pe.id, pe.codigo, pe.estado::text estado, pe.tipo_entrega::text tipo_entrega, pe.entrega_programada, pe.subtotal, pe.motivo_rechazo,
                       pe.despacho, pe.total, pe.nota, pe.alergia_avisada, pe.aceptar_antes, pe.creado_en, pe.clienta_id, pe.pasteleria_id,
                       pa.nombre pasteleria, pa.slug, pa.direccion pasteleria_direccion,
                       d.calle dir_calle, d.numero dir_numero, d.depto dir_depto, d.comuna dir_comuna,
                       (select g.boleta from pedidos.pagos g where g.pedido_id = pe.id and g.estado in ('aprobado', 'reembolso_pendiente', 'reembolsado') limit 1) boleta,
                       (select g.estado::text from pedidos.pagos g where g.pedido_id = pe.id order by g.creado_en desc limit 1) pago
                from pedidos.pedidos pe join catalogo.pastelerias pa on pa.id = pe.pasteleria_id
                left join usuarios.direcciones d on d.id = pe.direccion_id
                where pe.codigo = :codigo""", Map.of("codigo", codigo));
        if (filas.isEmpty()) throw noExiste();
        Map<String, Object> d = new LinkedHashMap<>(filas.get(0));
        boolean esClienta = p.id().equals(d.get("clienta_id"));
        boolean esPasteleria = p.pasteleriaId() != null && p.pasteleriaId().equals(d.get("pasteleria_id"));
        if (!esClienta && !esPasteleria) throw noExiste();       // un pedido ajeno se responde como si no existiera
        UUID id = (UUID) d.remove("id");
        d.remove("clienta_id");
        d.remove("pasteleria_id");
        armarDireccion(d);
        d.put("items", items(id));
        d.put("historial", db.queryForList("select estado::text estado, creado_en from pedidos.pedido_estados where pedido_id = :id order by id", Map.of("id", id)));
        // La reseña del pedido (si ya opinó) y si todavía puede opinar (solo la clienta, con el pedido entregado)
        List<Map<String, Object>> r = db.queryForList("select estrellas, texto, respuesta from catalogo.resenas where pedido_id = :id", Map.of("id", id));
        d.put("resena", r.isEmpty() ? null : r.get(0));
        d.put("puede_opinar", esClienta && r.isEmpty() && "entregado".equals(d.get("estado")));
        // Los productos del pedido, para elegir de cuál opina
        if (esClienta) d.put("productos", db.queryForList("""
                select distinct pr.id::text id, pr.nombre from pedidos.pedido_items i
                join catalogo.productos pr on pr.id = i.producto_id where i.pedido_id = :id order by pr.nombre""", Map.of("id", id)));
        return d;
    }

    /** Las líneas de un pedido. */
    List<Map<String, Object>> items(UUID pedido) {
        return db.queryForList("select nombre, cantidad, precio_unitario, personalizacion->>'texto' texto from pedidos.pedido_items where pedido_id = :id order by nombre",
                Map.of("id", pedido));
    }

    /**
     * Tablero de la pastelería: sus pedidos pagados en adelante (los últimos 100).
     * Trae también el desglose (subtotal, despacho, comisión), el avatar de la clienta y cuántos pedidos le ha hecho.
     * La dirección de despacho se descifra solo mientras el pedido está activo: entregado o cancelado ya no se muestra.
     */
    public List<Map<String, Object>> tablero(Persona p) {
        soloPasteleria(p);
        List<Map<String, Object>> lista = db.queryForList("""
                select pe.id, pe.codigo, pe.estado::text estado, pe.tipo_entrega::text tipo_entrega, pe.entrega_programada, pe.total,
                       pe.subtotal - pe.comision ganancia, pe.subtotal, pe.despacho, pe.comision, pe.motivo_rechazo,
                       pe.alergia_avisada, pe.nota, pe.aceptar_antes, split_part(u.nombre, ' ', 1) clienta, u.avatar->>'avatar' clienta_avatar, u.avatar->>'colores' clienta_colores,
                       (select count(*) from pedidos.pedidos o where o.clienta_id = pe.clienta_id and o.pasteleria_id = pe.pasteleria_id
                          and o.estado <> 'pendiente_pago') pedidos_contigo,
                       case when pe.estado in ('aceptado', 'preparando', 'listo', 'en_camino', 'pagado') then d.calle end dir_calle,
                       case when pe.estado in ('aceptado', 'preparando', 'listo', 'en_camino', 'pagado') then d.numero end dir_numero,
                       case when pe.estado in ('aceptado', 'preparando', 'listo', 'en_camino', 'pagado') then d.depto end dir_depto,
                       d.comuna dir_comuna
                from pedidos.pedidos pe join usuarios.usuarios u on u.id = pe.clienta_id
                left join usuarios.direcciones d on d.id = pe.direccion_id
                where pe.pasteleria_id = :pa and pe.estado <> 'pendiente_pago'
                order by case pe.estado when 'pagado' then 0 when 'aceptado' then 1 when 'preparando' then 2 when 'listo' then 3
                         when 'en_camino' then 4 else 5 end, pe.entrega_programada limit 100""", Map.of("pa", p.pasteleriaId()));
        for (Map<String, Object> fila : lista) {
            fila.put("items", items((UUID) fila.remove("id")));
            // Dirección armada en un solo texto (o null si es retiro o el pedido ya terminó)
            armarDireccion(fila);
            // Avatar revisado (nombre conocido y colores #RRGGBB)
            fila.put("clienta_avatar", cl.emprendulce.pedidos.comun.Avatares.nombre((String) fila.get("clienta_avatar")));
            fila.put("clienta_colores", cl.emprendulce.pedidos.comun.Avatares.colores((String) fila.get("clienta_colores")));
        }
        return lista;
    }

    /**
     * La pastelería mueve un pedido al siguiente estado. Solo los pasos de PASOS son válidos
     * (no se puede saltar de pagado a entregado, ni despachar un pedido de retiro).
     * Devuelve el estado anterior, para que el pago sepa si debe reembolsar.
     */
    @Transactional
    public String cambiarEstado(Persona p, String codigo, String nuevo) {
        return cambiarEstado(p, codigo, nuevo, null);
    }

    /**
     * Igual que el anterior, con el motivo (obligatorio al rechazar: la clienta lo ve y le llega por correo).
     * Después del cambio avisa por Kafka para que Notificaciones mande el correo que corresponde:
     * aceptado (16), listo para retiro (06), en camino (17), entregado (08, para que opine) y rechazado (18).
     */
    @Transactional
    public String cambiarEstado(Persona p, String codigo, String nuevo, String motivo) {
        String motivoLimpio = motivo == null ? "" : motivo.replaceAll("<[^>]*>", "").strip();
        if ("cancelado".equals(nuevo) && motivoLimpio.length() < 5) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Cuéntale a la clienta por qué rechazas el pedido.");
        }
        soloPasteleria(p);
        marcarAutor(p);
        var filas = db.queryForList("select id, estado::text estado, tipo_entrega::text tipo from pedidos.pedidos where codigo = :c and pasteleria_id = :pa for update",
                new MapSqlParameterSource("c", codigo).addValue("pa", p.pasteleriaId()));
        if (filas.isEmpty()) throw noExiste();
        String actual = (String) filas.get(0).get("estado");
        if (!PASOS.getOrDefault(actual, Set.of()).contains(nuevo)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Ese pedido está " + actual.replace('_', ' ') + " y no puede pasar a " + nuevo.replace('_', ' ') + ".");
        }
        if ("en_camino".equals(nuevo) && "retiro".equals(filas.get(0).get("tipo"))) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Ese pedido es para retiro: márcalo como entregado.");
        }
        db.update("""
                update pedidos.pedidos set estado = cast(:e as pedidos.estado_pedido),
                       motivo_rechazo = case when :e = 'cancelado' then :motivo else motivo_rechazo end
                where id = :id""",
                new MapSqlParameterSource("e", nuevo).addValue("id", filas.get(0).get("id")).addValue("motivo", motivoLimpio));
        // Correo a la clienta según el nuevo estado ("preparando" no manda correo, para no llenarle la bandeja)
        boolean retiro = "retiro".equals(filas.get(0).get("tipo"));
        String evento = switch (nuevo) {
            case "aceptado" -> "PEDIDO_ACEPTADO";
            case "listo" -> retiro ? "PEDIDO_LISTO" : null;      // con despacho avisa cuando sale ("en camino")
            case "en_camino" -> "PEDIDO_EN_CAMINO";
            case "entregado" -> "PEDIDO_ENTREGADO";
            case "cancelado" -> "PEDIDO_RECHAZADO";
            default -> null;
        };
        if (evento != null) {
            Map<String, Object> datos = datosCorreo(codigo);
            if ("cancelado".equals(nuevo)) datos.put("motivo", motivoLimpio);
            eventos.publicar(evento, codigo, datos);
        }
        return actual;
    }

    /** Los datos que necesitan los correos y avisos de un pedido (clienta, pastelería y su usuario, líneas, montos, plazo para aceptar). */
    public Map<String, Object> datosCorreo(String codigo) {
        Map<String, Object> d = new LinkedHashMap<>(db.queryForMap("""
                select pe.id, pe.tipo_entrega::text tipo_entrega, pe.entrega_programada, pe.aceptar_antes, pe.subtotal, pe.despacho, pe.comision, pe.total,
                       pe.alergia_avisada, uc.nombre clienta_nombre, uc.correo clienta_correo, pa.nombre pasteleria, pa.direccion || ', ' || pa.comuna pasteleria_direccion,
                       up.id::text pasteleria_usuario_id, up.nombre pasteleria_nombre, up.correo pasteleria_correo,
                       d.calle dir_calle, d.numero dir_numero, d.depto dir_depto, d.comuna dir_comuna,
                       (select g.boleta from pedidos.pagos g where g.pedido_id = pe.id and g.estado = 'aprobado' limit 1) boleta
                from pedidos.pedidos pe
                join usuarios.usuarios uc on uc.id = pe.clienta_id
                join catalogo.pastelerias pa on pa.id = pe.pasteleria_id
                join usuarios.usuarios up on up.id = pa.usuario_id
                left join usuarios.direcciones d on d.id = pe.direccion_id
                where pe.codigo = :c""", Map.of("c", codigo)));
        armarDireccion(d);
        UUID id = (UUID) d.remove("id");
        d.put("items", items(id));
        // La fecha viaja en formato ISO (UTC) para que Notificaciones la muestre en hora de Chile
        Object e = d.get("entrega_programada");
        d.put("entrega_programada", e instanceof java.sql.Timestamp t ? t.toInstant().toString()
                : e instanceof OffsetDateTime o ? o.toInstant().toString() : String.valueOf(e));
        // Hasta cuándo puede aceptar la pastelería (para el aviso al celular); null si no aplica
        Object a = d.get("aceptar_antes");
        d.put("aceptar_antes", a instanceof java.sql.Timestamp t ? t.toInstant().toString()
                : a instanceof OffsetDateTime o ? o.toInstant().toString() : null);
        return d;
    }

    /**
     * La clienta opina de su pedido entregado.
     * 1. El pedido tiene que ser suyo y estar entregado (si no, "no existe" o un aviso claro).
     * 2. Solo una opinión por pedido.
     * 3. Si elige un producto, tiene que ser uno de los de ese pedido.
     * La base vuelve a revisar todo (trigger) y recalcula las estrellas de la pastelería.
     */
    @Transactional
    public Map<String, Object> opinar(Persona p, String codigo, NuevaResena r) {
        var filas = db.queryForList("select id, clienta_id, estado::text estado from pedidos.pedidos where codigo = :c for update", Map.of("c", codigo));
        if (filas.isEmpty() || !p.id().equals(filas.get(0).get("clienta_id"))) throw noExiste();
        UUID pedido = (UUID) filas.get(0).get("id");
        if (!"entregado".equals(filas.get(0).get("estado"))) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Podrás opinar cuando el pedido esté entregado.");
        }
        Integer ya = db.queryForObject("select count(*) from catalogo.resenas where pedido_id = :id", Map.of("id", pedido), Integer.class);
        if (ya != null && ya > 0) throw new ErrorNegocio(HttpStatus.CONFLICT, "Ya opinaste sobre este pedido. ¡Gracias!");
        UUID producto = r.productoId();
        if (producto != null) {
            Integer es = db.queryForObject("select count(*) from pedidos.pedido_items where pedido_id = :id and producto_id = :pr",
                    new MapSqlParameterSource("id", pedido).addValue("pr", producto), Integer.class);
            if (es == null || es == 0) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige uno de los productos de tu pedido.");
        } else {
            // Sin elegir: el primer producto del pedido (así la opinión sale también en la página del producto)
            List<UUID> uno = db.queryForList("select producto_id from pedidos.pedido_items where pedido_id = :id and producto_id is not null order by nombre limit 1",
                    Map.of("id", pedido), UUID.class);
            producto = uno.isEmpty() ? null : uno.get(0);
        }
        String texto = r.texto() == null ? null : r.texto().replaceAll("<[^>]*>", "").strip();
        if (texto != null && texto.isEmpty()) texto = null;
        marcarAutor(p);
        db.update("""
                insert into catalogo.resenas (pedido_id, clienta_id, pasteleria_id, producto_id, estrellas, texto)
                select pe.id, pe.clienta_id, pe.pasteleria_id, :pr, :e, :t from pedidos.pedidos pe where pe.id = :id""",
                new MapSqlParameterSource("id", pedido).addValue("pr", producto).addValue("e", r.estrellas()).addValue("t", texto));
        return Map.of("estrellas", r.estrellas(), "texto", texto == null ? "" : texto);
    }

    // ----- Ayudantes -----

    /**
     * Descifra la dirección de despacho y la deja en un solo texto: "Calle 123, depto 4, Comuna".
     * Saca los campos sueltos (dir_*) para que no viajen a la web ni a los correos.
     */
    private void armarDireccion(Map<String, Object> d) {
        String calle = cifrado.descifrar((String) d.remove("dir_calle"));
        String numero = cifrado.descifrar((String) d.remove("dir_numero"));
        String depto = cifrado.descifrar((String) d.remove("dir_depto"));
        String comuna = (String) d.remove("dir_comuna");
        d.put("direccion", calle == null ? null : calle + " " + numero + (depto == null || depto.isBlank() ? "" : ", " + depto) + ", " + comuna);
    }

    /** Le dice a la base quién hace el cambio (lo usan el historial y la auditoría). */
    private void marcarAutor(Persona p) {
        db.queryForObject("select set_config('emprendulce.usuario', :u, true)", Map.of("u", p.id().toString()), String.class);
    }

    /** Tiempos que una pastelería puede elegir para aceptar pedidos (en minutos). */
    public static final List<Integer> MINUTOS_PERMITIDOS = List.of(15, 30, 60, 120, 240);

    /** Esta parte lee el tiempo que eligió la pastelería para aceptar pedidos. */
    /**
     * Resumen del panel de la pastelería (solo cantidades: la plata y las ganancias están en la app).
     * 1. Ahora: por aceptar (y el plazo más cercano), en preparación, listos y para entregar hoy.
     * 2. Pedidos por día de los últimos 7 días (hora de Chile), sin contar los sin pagar ni cancelados.
     * 3. Lo más pedido en los últimos 30 días (top 5, por unidades).
     * 4. Las próximas 5 entregas.
     */
    public Map<String, Object> resumen(Persona p) {
        soloPasteleria(p);
        var pa = new MapSqlParameterSource("pa", p.pasteleriaId());
        // 1. Ahora
        Map<String, Object> ahora = db.queryForMap("""
                select count(*) filter (where estado = 'pagado') por_aceptar,
                       min(aceptar_antes) filter (where estado = 'pagado') aceptar_antes,
                       count(*) filter (where estado in ('aceptado', 'preparando')) preparando,
                       count(*) filter (where estado = 'listo') listos,
                       count(*) filter (where estado in ('pagado', 'aceptado', 'preparando', 'listo', 'en_camino')
                                        and (entrega_programada at time zone 'America/Santiago')::date = (now() at time zone 'America/Santiago')::date) para_hoy
                from pedidos.pedidos where pasteleria_id = :pa""", pa);
        // 2. Por día (los 7 días aunque no haya pedidos)
        List<Map<String, Object>> dias = db.queryForList("""
                select d::date::text dia, count(pe.id) pedidos
                from generate_series((now() at time zone 'America/Santiago')::date - 6, (now() at time zone 'America/Santiago')::date, interval '1 day') d
                left join pedidos.pedidos pe on pe.pasteleria_id = :pa
                     and (pe.creado_en at time zone 'America/Santiago')::date = d::date
                     and pe.estado not in ('pendiente_pago', 'cancelado')
                group by d order by d""", pa);
        // 3. Lo más pedido
        List<Map<String, Object>> top = db.queryForList("""
                select coalesce(pr.nombre, i.nombre) nombre, sum(i.cantidad)::int unidades
                from pedidos.pedido_items i
                join pedidos.pedidos pe on pe.id = i.pedido_id
                left join catalogo.productos pr on pr.id = i.producto_id
                where pe.pasteleria_id = :pa and pe.estado not in ('pendiente_pago', 'cancelado') and pe.creado_en > now() - interval '30 days'
                group by 1 order by 2 desc, 1 limit 5""", pa);
        // 4. Próximas entregas
        List<Map<String, Object>> proximas = db.queryForList("""
                select pe.codigo, pe.estado::text estado, pe.tipo_entrega::text tipo_entrega, pe.entrega_programada, split_part(u.nombre, ' ', 1) clienta
                from pedidos.pedidos pe join usuarios.usuarios u on u.id = pe.clienta_id
                where pe.pasteleria_id = :pa and pe.estado in ('pagado', 'aceptado', 'preparando', 'listo', 'en_camino')
                order by pe.entrega_programada limit 5""", pa);
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("ahora", ahora);
        r.put("dias", dias);
        r.put("masPedidos", top);
        r.put("proximas", proximas);
        return r;
    }

    public Map<String, Object> ajustes(Persona p) {
        soloPasteleria(p);
        Integer minutos = db.queryForObject("select minutos_aceptar from catalogo.pastelerias where id = :pa",
                Map.of("pa", p.pasteleriaId()), Integer.class);
        return Map.of("minutosAceptar", minutos, "permitidos", MINUTOS_PERMITIDOS);
    }

    /**
     * Esta parte guarda el nuevo tiempo. Solo vale para los pedidos que se paguen desde ahora:
     * los que ya están esperando mantienen su plazo.
     */
    public Map<String, Object> cambiarAjustes(Persona p, Formularios.Ajustes a) {
        soloPasteleria(p);
        if (!MINUTOS_PERMITIDOS.contains(a.minutosAceptar())) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige 15, 30, 60, 120 o 240 minutos.");
        db.update("update catalogo.pastelerias set minutos_aceptar = :m where id = :pa",
                Map.of("m", a.minutosAceptar(), "pa", p.pasteleriaId()));
        return ajustes(p);
    }

    private static void soloPasteleria(Persona p) {
        if (!p.esPasteleria()) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Esta parte es solo para pastelerías.");
    }

    private static ErrorNegocio noExiste() {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese pedido no existe.");
    }

    /** Quita etiquetas HTML y espacios de más; vacío pasa a null. */
    static String limpiar(String s) {
        if (s == null) return null;
        String t = s.replaceAll("<[^>]*>", "").strip();
        return t.isEmpty() ? null : t;
    }

    /** Texto como valor JSON seguro (con comillas y caracteres especiales escapados). */
    static String jsonTexto(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                default -> { if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            }
        }
        return b.append('"').toString();
    }
}
