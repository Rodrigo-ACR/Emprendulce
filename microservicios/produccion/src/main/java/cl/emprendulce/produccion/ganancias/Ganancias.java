package cl.emprendulce.produccion.ganancias;

import cl.emprendulce.produccion.comun.ErrorNegocio;
import cl.emprendulce.produccion.comun.Persona;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Ganancias de la pastelería por mes (solo en la app).
 *
 * Reglas (las mismas del panel del admin y del tablero de pedidos):
 *  - Una venta es un pedido pagado que no se canceló, contado el día en que se hizo (hora de Chile).
 *  - Ventas = lo cobrado por los productos (sin el despacho). Ganancia = ventas - comisión de Emprendulce.
 *  - Recibes = ganancia + despacho: el despacho lo hace la pastelería, así que ese cobro es completo suyo.
 *  - Las semanas del mes van del 1 al 7, del 8 al 14, del 15 al 21 y del 22 al final.
 *  - Emprendulce le paga a las pastelerías los viernes (si hoy es viernes, el pago es hoy).
 */
@Service
public class Ganancias {

    static final ZoneId CHILE = ZoneId.of("America/Santiago");
    static final Locale ES = Locale.forLanguageTag("es-CL");
    /** Cuántos meses hacia atrás se pueden revisar. */
    static final int MESES_ATRAS = 12;
    // Con espacios a los lados: los bloques de texto de Java se comen el espacio del final de cada línea
    private static final String ES_VENTA = " pe.estado not in ('pendiente_pago', 'cancelado') ";

    private final NamedParameterJdbcTemplate db;

    public Ganancias(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    // ---------- Lo que se responde ----------

    /** Un mes para elegir ("2026-12", "Diciembre"). */
    public record Mes(String mes, String nombre) {}

    /** Ventas de una semana del mes. */
    public record Semana(String etiqueta, long ventas) {}

    /** El producto que más vendió en plata, y qué parte de las ventas fue. */
    public record MasRentable(String nombre, String icono, String foto, int porcentaje, long ventas) {}

    /** Lo de Merma Cero del mes: kilos salvados y packs vendidos. */
    public record MermaMes(double kgSalvados, int packsVendidos, long ventasPacks) {}

    /** El próximo pago de Emprendulce: fecha ("2026-12-26") y texto ("viernes 26 de diciembre"). */
    public record ProximoPago(String fecha, String texto) {}

    /** Todo lo que muestra la pantalla de Ganancias. variacion: % de ventas contra el mes anterior (null si no había ventas). */
    public record Resumen(String mes, List<Mes> meses, long ventas, long comision, int porcentajeComision, long ganancia, long despacho, long recibes, int pedidos,
                          Integer variacion, List<Semana> semanas, MasRentable masRentable, MermaMes merma, ProximoPago proximoPago) {}

    // ---------- Lo que se puede hacer ----------

    /** Resumen de un mes ("2026-12"; null = el mes actual). Solo meses de este año hacia atrás, hasta 12. */
    public Resumen resumen(Persona p, String mesTexto) {
        UUID pa = soloPasteleria(p);
        LocalDate hoy = LocalDate.now(CHILE);
        YearMonth actual = YearMonth.from(hoy);
        YearMonth mes = leerMes(mesTexto, actual);
        LocalDate desde = mes.atDay(1);
        LocalDate hasta = mes.atEndOfMonth();

        // 1. Totales del mes y del mes anterior (para la variación)
        Map<String, Object> t = totales(pa, desde, hasta);
        long ventas = ((Number) t.get("ventas")).longValue();
        long comision = ((Number) t.get("comision")).longValue();
        long despacho = ((Number) t.get("despacho")).longValue();
        int pedidos = ((Number) t.get("pedidos")).intValue();
        YearMonth anterior = mes.minusMonths(1);
        long ventasAntes = ((Number) totales(pa, anterior.atDay(1), anterior.atEndOfMonth()).get("ventas")).longValue();
        Integer variacion = ventasAntes == 0 ? null : (int) Math.round((ventas - ventasAntes) * 100.0 / ventasAntes);
        int porcentaje = ventas == 0 ? 0 : (int) Math.round(comision * 100.0 / ventas);

        // 2. Los últimos 3 meses para las pestañas (el elegido siempre está)
        List<Mes> meses = new ArrayList<>();
        for (int i = 2; i >= 0; i--) meses.add(mes(actual.minusMonths(i)));
        if (meses.stream().noneMatch(m -> m.mes().equals(mes.toString()))) meses.add(0, mes(mes));

        return new Resumen(mes.toString(), meses, ventas, comision, porcentaje, ventas - comision, despacho, ventas - comision + despacho, pedidos, variacion,
                semanas(pa, mes), masRentable(pa, desde, hasta, ventas), merma(pa, desde, hasta), proximoPago(hoy));
    }

    // ---------- Partes internas ----------

    /** Solo pastelerías: devuelve el id de su pastelería. */
    static UUID soloPasteleria(Persona p) {
        if (p == null || !p.esPasteleria()) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Esto es solo para pastelerías.");
        return p.pasteleriaId();
    }

    /** Lee "2026-12"; revisa que no sea del futuro ni de hace más de 12 meses. */
    static YearMonth leerMes(String texto, YearMonth actual) {
        if (texto == null || texto.isBlank()) return actual;
        YearMonth m;
        try {
            m = YearMonth.parse(texto.trim());
        } catch (DateTimeParseException e) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El mes va como 2026-12.");
        }
        if (m.isAfter(actual) || m.isBefore(actual.minusMonths(MESES_ATRAS))) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Solo se pueden ver los últimos " + MESES_ATRAS + " meses.");
        }
        return m;
    }

    /** Ventas, comisión, despacho y número de pedidos entre dos días (incluidos). */
    private Map<String, Object> totales(UUID pa, LocalDate desde, LocalDate hasta) {
        return db.queryForMap("""
                select coalesce(sum(pe.subtotal), 0) ventas, coalesce(sum(pe.comision), 0) comision,
                       coalesce(sum(pe.despacho), 0) despacho, count(*) pedidos
                from pedidos.pedidos pe
                where pe.pasteleria_id = :pa and """ + ES_VENTA + """
                  and (pe.creado_en at time zone 'America/Santiago')::date between :desde and :hasta""",
                rango(pa, desde, hasta));
    }

    /** Ventas de cada semana del mes (1-7, 8-14, 15-21, 22-fin). */
    private List<Semana> semanas(UUID pa, YearMonth mes) {
        long[] v = new long[4];
        db.query("""
                select least((extract(day from pe.creado_en at time zone 'America/Santiago')::int - 1) / 7, 3) semana,
                       sum(pe.subtotal) ventas
                from pedidos.pedidos pe
                where pe.pasteleria_id = :pa and """ + ES_VENTA + """
                  and (pe.creado_en at time zone 'America/Santiago')::date between :desde and :hasta
                group by 1""",
                rango(pa, mes.atDay(1), mes.atEndOfMonth()),
                rs -> { v[rs.getInt("semana")] = rs.getLong("ventas"); });
        List<Semana> lista = new ArrayList<>();
        for (int i = 0; i < 4; i++) lista.add(new Semana("Sem " + (i + 1), v[i]));
        return lista;
    }

    /** El producto que más plata trajo en el mes (sin contar los packs de Merma Cero). */
    private MasRentable masRentable(UUID pa, LocalDate desde, LocalDate hasta, long ventasMes) {
        List<MasRentable> r = db.query("""
                select pr.nombre, c.icono, pr.foto, sum(pi.cantidad * pi.precio_unitario) ventas
                from pedidos.pedidos pe
                join pedidos.pedido_items pi on pi.pedido_id = pe.id
                join catalogo.productos pr on pr.id = pi.producto_id
                join catalogo.categorias c on c.id = pr.categoria_id
                where pe.pasteleria_id = :pa and """ + ES_VENTA + """
                  and (pe.creado_en at time zone 'America/Santiago')::date between :desde and :hasta
                group by pr.id, pr.nombre, c.icono, pr.foto order by ventas desc limit 1""",
                rango(pa, desde, hasta),
                (rs, i) -> new MasRentable(rs.getString("nombre"), rs.getString("icono"), rs.getString("foto"),
                        ventasMes == 0 ? 0 : (int) Math.min(100, Math.round(rs.getLong("ventas") * 100.0 / ventasMes)), rs.getLong("ventas")));
        return r.isEmpty() ? null : r.get(0);
    }

    /** Kilos salvados y packs vendidos de los packs publicados en el mes. */
    private MermaMes merma(UUID pa, LocalDate desde, LocalDate hasta) {
        Map<String, Object> m = db.queryForMap("""
                select coalesce(sum((cantidad - disponibles) * kg_estimados), 0) kg, coalesce(sum(cantidad - disponibles), 0) vendidos,
                       coalesce(sum((cantidad - disponibles) * precio), 0) ventas
                from merma.packs_merma
                where pasteleria_id = :pa and (creado_en at time zone 'America/Santiago')::date between :desde and :hasta""",
                rango(pa, desde, hasta));
        double kg = ((BigDecimal) m.get("kg")).setScale(1, RoundingMode.HALF_UP).doubleValue();
        return new MermaMes(kg, ((Number) m.get("vendidos")).intValue(), ((Number) m.get("ventas")).longValue());
    }

    /** El viernes de esta semana (o hoy si es viernes). */
    public static ProximoPago proximoPago(LocalDate hoy) {
        LocalDate viernes = hoy.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY));
        String texto = viernes.getDayOfWeek().getDisplayName(TextStyle.FULL, ES) + " " + viernes.getDayOfMonth() + " de "
                + viernes.getMonth().getDisplayName(TextStyle.FULL, ES);
        return new ProximoPago(viernes.toString(), texto);
    }

    /** "2026-12" con su nombre ("Diciembre"). */
    static Mes mes(YearMonth m) {
        String n = m.getMonth().getDisplayName(TextStyle.FULL, ES);
        return new Mes(m.toString(), n.substring(0, 1).toUpperCase(ES) + n.substring(1));
    }

    /** Parámetros de la pastelería y el rango de días. */
    private static MapSqlParameterSource rango(UUID pa, LocalDate desde, LocalDate hasta) {
        return new MapSqlParameterSource("pa", pa).addValue("desde", desde).addValue("hasta", hasta);
    }
}
