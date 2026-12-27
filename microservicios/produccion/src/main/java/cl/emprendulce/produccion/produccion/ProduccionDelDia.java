package cl.emprendulce.produccion.produccion;

import cl.emprendulce.produccion.comun.ErrorNegocio;
import cl.emprendulce.produccion.comun.Persona;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Producción del día de una pastelería.
 *
 * Cómo arma la lista de hoy:
 *  - Pedidas: unidades de los pedidos que se entregan hoy (pagados, aceptados, en preparación o listos).
 *  - Sugerencia: promedio de lo vendido los últimos 4 días iguales (por ejemplo, los últimos 4 sábados).
 *    Se sugiere hornear el mayor entre lo pedido y ese promedio (redondeado).
 *  - Lo que la pastelería ya ajustó o marcó como listo queda en produccion.tandas.
 * Todo en hora de Chile.
 */
@Service
public class ProduccionDelDia {

    static final ZoneId CHILE = ZoneId.of("America/Santiago");
    static final Locale ES = Locale.forLanguageTag("es-CL");
    /** Cuántas semanas hacia atrás mira la sugerencia. */
    static final int SEMANAS = 4;

    private final NamedParameterJdbcTemplate db;

    public ProduccionDelDia(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    // ---------- Lo que se responde ----------

    /** Un producto de la producción de hoy. hasta: hora del primer pedido que lo necesita ("10:00"), o null. */
    public record Item(UUID productoId, String nombre, String categoria, String icono, String foto, int pedidas, double promedio,
                       int sugerido, int unidades, boolean hecho, String hasta) {}

    /** La sugerencia destacada: un producto, el texto y lo vendido los últimos 4 días iguales (del más antiguo al más nuevo). */
    public record Sugerencia(UUID productoId, String nombre, String texto, List<Integer> historial, int sugerido) {}

    /** Un producto que no está en la lista de hoy y se puede agregar a mano. */
    public record Opcion(UUID productoId, String nombre) {}

    public record Hoy(String dia, String fecha, List<Item> items, Sugerencia sugerencia, List<Opcion> otros, int listos) {}

    // ---------- Lo que se puede hacer ----------

    /** Arma la producción de hoy de la pastelería. */
    public Hoy hoy(Persona p) {
        UUID pa = soloPasteleria(p);
        LocalDate hoy = LocalDate.now(CHILE);
        Map<UUID, String[]> productos = productos(pa);
        Map<UUID, int[]> pedidas = pedidasHoy(pa, hoy);              // [unidades, minutos del primero]
        Map<UUID, int[]> historial = historial(pa, hoy);             // unidades de cada uno de los últimos 4 días iguales
        Map<UUID, Object[]> tandas = tandas(pa, hoy);                // [unidades, hecho]

        // Esta parte junta todo en la lista: productos con pedidos, con ventas en días iguales o ya agregados a mano
        List<Item> items = new ArrayList<>();
        for (var e : productos.entrySet()) {
            UUID id = e.getKey();
            int ped = pedidas.containsKey(id) ? pedidas.get(id)[0] : 0;
            int[] h = historial.getOrDefault(id, new int[SEMANAS]);
            double prom = promedio(h);
            if (ped == 0 && prom == 0 && !tandas.containsKey(id)) continue;
            int sug = Math.max(ped, (int) Math.round(prom));
            Object[] t = tandas.get(id);
            int unidades = t != null ? (int) t[0] : sug;
            boolean hecho = t != null && (boolean) t[1];
            String hasta = pedidas.containsKey(id) ? hora(pedidas.get(id)[1]) : null;
            items.add(new Item(id, e.getValue()[0], e.getValue()[1], e.getValue()[3], e.getValue()[2], ped, Math.round(prom * 10) / 10.0, sug, unidades, hecho, hasta));
        }
        // Primero lo que falta, después lo listo; dentro de cada grupo, lo que se entrega antes
        items.sort(Comparator.comparing(Item::hecho)
                .thenComparing(i -> i.hasta() == null ? "99:99" : i.hasta())
                .thenComparing(Item::nombre));

        List<Opcion> otros = productos.entrySet().stream()
                .filter(e -> items.stream().noneMatch(i -> i.productoId().equals(e.getKey())))
                .map(e -> new Opcion(e.getKey(), e.getValue()[0]))
                .sorted(Comparator.comparing(Opcion::nombre))
                .toList();

        int listos = (int) items.stream().filter(Item::hecho).count();
        String fecha = hoy.format(DateTimeFormatter.ISO_LOCAL_DATE);
        return new Hoy(nombreDia(hoy.getDayOfWeek()), fecha, items, sugerencia(items, historial, hoy.getDayOfWeek()), otros, listos);
    }

    /**
     * Guarda las unidades de un producto para hoy y si ya está listo.
     * Sirve también para agregar a mano un producto que no estaba (por ejemplo, para la vitrina).
     */
    @Transactional
    public void guardar(Persona p, UUID productoId, int unidades, boolean hecho) {
        UUID pa = soloPasteleria(p);
        revisarProducto(pa, productoId);
        db.update("""
                insert into produccion.tandas (pasteleria_id, producto_id, dia, unidades, hecho, hecho_en)
                values (:pa, :pr, :dia, :u, :h, case when :h then now() end)
                on conflict (pasteleria_id, producto_id, dia) do update
                set unidades = excluded.unidades, hecho = excluded.hecho,
                    hecho_en = case when excluded.hecho then coalesce(produccion.tandas.hecho_en, now()) end""",
                new MapSqlParameterSource("pa", pa).addValue("pr", productoId).addValue("dia", LocalDate.now(CHILE))
                        .addValue("u", unidades).addValue("h", hecho));
    }

    /** Quita de la lista de hoy un producto agregado a mano (si tiene pedidos, igual vuelve a aparecer). */
    @Transactional
    public void quitar(Persona p, UUID productoId) {
        UUID pa = soloPasteleria(p);
        db.update("delete from produccion.tandas where pasteleria_id = :pa and producto_id = :pr and dia = :dia",
                new MapSqlParameterSource("pa", pa).addValue("pr", productoId).addValue("dia", LocalDate.now(CHILE)));
    }

    /** Marca como listo todo lo de hoy, con las unidades que se ven en la lista. Devuelve cuántos marcó. */
    @Transactional
    public int todoListo(Persona p) {
        Hoy h = hoy(p);
        for (Item i : h.items()) {
            if (!i.hecho()) guardar(p, i.productoId(), i.unidades(), true);
        }
        return (int) h.items().stream().filter(i -> !i.hecho()).count();
    }

    // ---------- Partes internas ----------

    /** Solo pastelerías: devuelve el id de su pastelería. */
    static UUID soloPasteleria(Persona p) {
        if (p == null || !p.esPasteleria()) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Esto es solo para pastelerías.");
        return p.pasteleriaId();
    }

    /** Revisa que el producto sea de esta pastelería y no esté borrado. */
    private void revisarProducto(UUID pa, UUID productoId) {
        Integer n = db.queryForObject("select count(*) from catalogo.productos where id = :pr and pasteleria_id = :pa and eliminado_en is null",
                new MapSqlParameterSource("pr", productoId).addValue("pa", pa), Integer.class);
        if (n == null || n == 0) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "No encontramos ese producto en tu tienda.");
    }

    /** Productos activos de la pastelería: id -> [nombre, categoría, foto, ícono de la categoría]. */
    private Map<UUID, String[]> productos(UUID pa) {
        Map<UUID, String[]> m = new LinkedHashMap<>();
        db.query("""
                select pr.id, pr.nombre, c.nombre categoria, c.icono, pr.foto from catalogo.productos pr
                join catalogo.categorias c on c.id = pr.categoria_id
                where pr.pasteleria_id = :pa and pr.eliminado_en is null order by pr.nombre""",
                Map.of("pa", pa), rs -> {
                    m.put((UUID) rs.getObject("id"), new String[] {rs.getString("nombre"), rs.getString("categoria"), rs.getString("foto"), rs.getString("icono")});
                });
        return m;
    }

    /** Unidades pedidas para hoy por producto, y la hora (en minutos) del primer pedido que lo necesita. */
    private Map<UUID, int[]> pedidasHoy(UUID pa, LocalDate hoy) {
        Map<UUID, int[]> m = new HashMap<>();
        db.query("""
                select pi.producto_id, sum(pi.cantidad)::int unidades, min(pe.entrega_programada) primero
                from pedidos.pedidos pe join pedidos.pedido_items pi on pi.pedido_id = pe.id
                where pe.pasteleria_id = :pa and pi.producto_id is not null
                  and pe.estado in ('pagado', 'aceptado', 'preparando', 'listo')
                  and (pe.entrega_programada at time zone 'America/Santiago')::date = :hoy
                group by pi.producto_id""",
                new MapSqlParameterSource("pa", pa).addValue("hoy", hoy), rs -> {
                    var t = ((Timestamp) rs.getObject("primero")).toInstant().atZone(CHILE);
                    m.put((UUID) rs.getObject("producto_id"), new int[] {rs.getInt("unidades"), t.getHour() * 60 + t.getMinute()});
                });
        return m;
    }

    /**
     * Lo vendido de cada producto los últimos 4 días iguales a hoy (posiciones 0 a 3, del más antiguo al más nuevo).
     * Cuentan los pedidos que no se cancelaron.
     */
    private Map<UUID, int[]> historial(UUID pa, LocalDate hoy) {
        List<LocalDate> dias = new ArrayList<>();
        for (int s = SEMANAS; s >= 1; s--) dias.add(hoy.minusWeeks(s));
        Map<UUID, int[]> m = new HashMap<>();
        db.query("""
                select pi.producto_id, (pe.entrega_programada at time zone 'America/Santiago')::date dia, sum(pi.cantidad)::int unidades
                from pedidos.pedidos pe join pedidos.pedido_items pi on pi.pedido_id = pe.id
                where pe.pasteleria_id = :pa and pi.producto_id is not null
                  and pe.estado in ('pagado', 'aceptado', 'preparando', 'listo', 'en_camino', 'entregado')
                  and (pe.entrega_programada at time zone 'America/Santiago')::date in (:dias)
                group by 1, 2""",
                new MapSqlParameterSource("pa", pa).addValue("dias", dias), rs -> {
                    int pos = dias.indexOf(rs.getObject("dia", LocalDate.class));
                    if (pos >= 0) m.computeIfAbsent((UUID) rs.getObject("producto_id"), k -> new int[SEMANAS])[pos] = rs.getInt("unidades");
                });
        return m;
    }

    /** Lo que la pastelería ya guardó para hoy: producto -> [unidades, hecho]. */
    private Map<UUID, Object[]> tandas(UUID pa, LocalDate hoy) {
        Map<UUID, Object[]> m = new HashMap<>();
        db.query("select producto_id, unidades, hecho from produccion.tandas where pasteleria_id = :pa and dia = :dia",
                new MapSqlParameterSource("pa", pa).addValue("dia", hoy),
                rs -> { m.put((UUID) rs.getObject("producto_id"), new Object[] {rs.getInt("unidades"), rs.getBoolean("hecho")}); });
        return m;
    }

    /**
     * Elige el producto con más diferencia entre la sugerencia y lo pedido, y arma el texto.
     * Si ninguno tiene diferencia, igual explica por qué (sin ventas para comparar o se vendió lo pedido).
     */
    static Sugerencia sugerencia(List<Item> items, Map<UUID, int[]> historial, DayOfWeek dia) {
        String dias = plural(dia);
        Item mejor = items.stream().filter(i -> !i.hecho()).max(Comparator.comparingInt((Item i) -> i.sugerido() - i.pedidas())
                .thenComparingDouble(Item::promedio)).orElse(null);
        if (mejor == null) return null;
        List<Integer> h = new ArrayList<>();
        for (int v : historial.getOrDefault(mejor.productoId(), new int[SEMANAS])) h.add(v);
        String texto;
        if (mejor.sugerido() > mejor.pedidas()) {
            texto = "Para hoy " + nombreDia(dia).toLowerCase(ES) + " te sugiero hornear " + mejor.sugerido() + " de " + mejor.nombre()
                    + (mejor.pedidas() > 0 ? " en vez de " + mejor.pedidas() : "") + ". Los últimos " + SEMANAS + " " + dias
                    + " se vendieron " + formatoPromedio(mejor.promedio()) + " en promedio.";
        } else if (mejor.promedio() > 0) {
            texto = "Hoy hornea lo pedido: los últimos " + SEMANAS + " " + dias + " no se vendió más de " + mejor.nombre() + ".";
        } else {
            texto = "Todavía no hay ventas de otros " + dias + " para comparar: hornea lo pedido y la sugerencia se va armando sola.";
        }
        return new Sugerencia(mejor.productoId(), mejor.nombre(), texto, h, mejor.sugerido());
    }

    /** Promedio de lo vendido en los días iguales (cuentan también los días sin ventas). */
    static double promedio(int[] h) {
        if (h.length == 0) return 0;
        double s = 0;
        for (int v : h) s += v;
        return s / h.length;
    }

    /** "3,5" o "3" (sin decimal si es entero). */
    static String formatoPromedio(double v) {
        return v == Math.rint(v) ? String.valueOf((int) v) : String.format(ES, "%.1f", v);
    }

    /** "Sábado" */
    static String nombreDia(DayOfWeek d) {
        String n = d.getDisplayName(TextStyle.FULL, ES);
        return n.substring(0, 1).toUpperCase(ES) + n.substring(1);
    }

    /** "sábados", "lunes", "miércoles" (los que terminan en s no cambian). */
    static String plural(DayOfWeek d) {
        String n = d.getDisplayName(TextStyle.FULL, ES);
        return n.endsWith("s") ? n : n + "s";
    }

    /** Minutos del día a "HH:mm". */
    static String hora(int minutos) {
        return String.format("%02d:%02d", minutos / 60, minutos % 60);
    }
}
