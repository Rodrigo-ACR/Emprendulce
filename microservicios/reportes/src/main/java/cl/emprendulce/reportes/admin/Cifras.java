package cl.emprendulce.reportes.admin;

import cl.emprendulce.reportes.comun.ErrorNegocio;
import cl.emprendulce.reportes.comun.Persona;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * Las cifras del panel del admin: el resumen del mes y el reporte de comisiones.
 * Una venta cuenta cuando el pedido se pagó y no se canceló. Las fechas se cortan en hora de Chile.
 */
@Service
public class Cifras {

    /** Pedidos que cuentan como venta. */
    static final String VENTA = "pe.estado not in ('pendiente_pago', 'cancelado')";
    /** Inicio de un periodo en hora de Chile: date_trunc('month', ahora en Santiago) vuelto a la zona de la base. */
    static String inicio(String unidad) {
        return "(date_trunc('" + unidad + "', now() at time zone 'America/Santiago') at time zone 'America/Santiago')";
    }

    private final NamedParameterJdbcTemplate db;

    public Cifras(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    /**
     * Resumen del mes para la portada del admin:
     * 1. Ventas, comisión y pedidos del mes, comparados con el mes anterior completo.
     * 2. Pastelerías activas (y nuevas este mes), postulaciones y reseñas por revisar.
     * 3. Ventas de las últimas 6 semanas (para el gráfico).
     * 4. Pastelerías con más reclamos en 30 días: pedidos que rechazaron o dejaron vencer, y reseñas de 1 o 2 estrellas.
     * 5. Merma Cero: kilos de comida salvada este mes con los packs vendidos.
     * 6. Un resumen escrito con todo lo anterior (el "Resumen de Miga").
     */
    public Map<String, Object> resumen(Persona p) {
        soloAdmin(p);
        Map<String, Object> salida = new LinkedHashMap<>();

        // 1. Ventas del mes y del mes anterior
        Map<String, Object> mes = db.queryForMap("select coalesce(sum(pe.total), 0) ventas, coalesce(sum(pe.comision), 0) comision, count(*) pedidos "
                + "from emprendulce.pedidos pe where " + VENTA + " and pe.creado_en >= " + inicio("month"), Map.of());
        Map<String, Object> antes = db.queryForMap("select coalesce(sum(pe.total), 0) ventas, coalesce(sum(pe.comision), 0) comision "
                + "from emprendulce.pedidos pe where " + VENTA + " and pe.creado_en >= " + inicio("month") + " - interval '1 month' "
                + "and pe.creado_en < " + inicio("month"), Map.of());
        long ventas = num(mes.get("ventas")), ventasAntes = num(antes.get("ventas"));
        salida.put("ventasMes", ventas);
        salida.put("comisionMes", num(mes.get("comision")));
        salida.put("pedidosMes", num(mes.get("pedidos")));
        salida.put("variacionVentas", ventasAntes == 0 ? null : Math.round((ventas - ventasAntes) * 100.0 / ventasAntes));

        // 2. Pastelerías y bandejas pendientes
        Map<String, Object> pa = db.queryForMap("select count(*) filter (where estado = 'activa') activas, "
                + "count(*) filter (where estado = 'activa' and creado_en >= " + inicio("month") + ") nuevas from emprendulce.pastelerias", Map.of());
        salida.put("pasteleriasActivas", num(pa.get("activas")));
        salida.put("pasteleriasNuevas", num(pa.get("nuevas")));
        long postulaciones = num(db.queryForObject("select count(*) from emprendulce.postulaciones where estado in ('recibida', 'en_revision')", Map.of(), Long.class));
        long reportadas = num(db.queryForObject("select count(*) from emprendulce.resenas where reportada_en is not null and estado = 'publicada'", Map.of(), Long.class));
        salida.put("postulacionesPendientes", postulaciones);
        salida.put("resenasReportadas", reportadas);

        // 3. Ventas de las últimas 6 semanas (las semanas sin ventas aparecen con 0)
        salida.put("ventasPorSemana", db.queryForList("""
                with semanas as (
                  select generate_series(date_trunc('week', now() at time zone 'America/Santiago') - interval '5 weeks',
                                         date_trunc('week', now() at time zone 'America/Santiago'), interval '1 week') semana)
                select to_char(s.semana, 'DD-MM') semana, coalesce(sum(pe.total), 0) ventas
                from semanas s left join emprendulce.pedidos pe
                  on date_trunc('week', pe.creado_en at time zone 'America/Santiago') = s.semana
                 and pe.estado not in ('pendiente_pago', 'cancelado')
                group by s.semana order by s.semana""", Map.of()));

        // 4. Reclamos de los últimos 30 días
        List<Map<String, Object>> reclamos = db.queryForList("""
                select pa.nombre, pa.slug,
                       (select count(*) from emprendulce.pedidos pe
                         where pe.pasteleria_id = pa.id and pe.estado = 'cancelado' and pe.creado_en > now() - interval '30 days'
                           and exists (select 1 from emprendulce.pedido_estados h where h.pedido_id = pe.id and h.estado = 'pagado')) rechazados,
                       (select count(*) from emprendulce.resenas r
                         where r.pasteleria_id = pa.id and r.estrellas <= 2 and r.estado = 'publicada' and r.creado_en > now() - interval '30 days') malas
                from emprendulce.pastelerias pa where pa.estado <> 'suspendida'""", Map.of());
        List<Map<String, Object>> top = new ArrayList<>();
        for (Map<String, Object> r : reclamos) {
            long rech = num(r.get("rechazados")), malas = num(r.get("malas"));
            if (rech + malas == 0) continue;
            top.add(Map.of("nombre", r.get("nombre"), "slug", r.get("slug"), "reclamos", rech + malas,
                    "motivo", rech >= malas ? "Pedidos rechazados o sin aceptar" : "Reseñas de 1 o 2 estrellas"));
        }
        top.sort((a, b) -> Long.compare(num(b.get("reclamos")), num(a.get("reclamos"))));
        salida.put("reclamos", top.subList(0, Math.min(5, top.size())));

        // 5. Merma Cero: kilos salvados (packs vendidos x kilos estimados de cada pack)
        Map<String, Object> merma = db.queryForMap("""
                select coalesce(sum(kg_estimados * (cantidad - disponibles)) filter (where retiro_desde >= %1$s), 0) kg,
                       coalesce(sum(kg_estimados * (cantidad - disponibles)) filter (where retiro_desde >= %1$s - interval '1 month' and retiro_desde < %1$s), 0) kg_antes
                from emprendulce.packs_merma""".formatted(inicio("month")), Map.of());
        double kg = ((Number) merma.get("kg")).doubleValue(), kgAntes = ((Number) merma.get("kg_antes")).doubleValue();
        salida.put("kgSalvados", Math.round(kg * 10) / 10.0);
        salida.put("variacionKg", kgAntes == 0 ? null : Math.round((kg - kgAntes) * 100 / kgAntes));

        // 6. Resumen escrito (se arma con las cifras, sin inventar nada)
        salida.put("resumenMiga", resumenEscrito(postulaciones, reportadas, top, kg));
        return salida;
    }

    /** Arma el párrafo del "Resumen de Miga" a partir de las cifras reales. */
    static String resumenEscrito(long postulaciones, long reportadas, List<Map<String, Object>> top, double kg) {
        List<String> frases = new ArrayList<>();
        frases.add(postulaciones == 0 ? "No hay postulaciones esperando." : postulaciones == 1 ? "Hay 1 postulación por revisar." : "Hay " + postulaciones + " postulaciones por revisar.");
        if (!top.isEmpty()) {
            Map<String, Object> peor = top.get(0);
            frases.add("\"" + peor.get("nombre") + "\" tiene " + peor.get("reclamos") + " reclamo(s) en los últimos 30 días (" + ((String) peor.get("motivo")).toLowerCase() + ").");
        }
        if (reportadas > 0) frases.add(reportadas == 1 ? "Hay 1 reseña reportada." : "Hay " + reportadas + " reseñas reportadas.");
        if (kg > 0) frases.add("Este mes Merma Cero salvó " + String.format(Locale.of("es", "CL"), "%.1f", kg) + " kg de comida.");
        return String.join(" ", frases);
    }

    /**
     * Comisiones por pastelería en el periodo (semana, mes o año) y ventas por categoría.
     * A pagar = lo vendido en productos menos la comisión (el despacho va directo a la pastelería).
     */
    public Map<String, Object> comisiones(Persona p, String periodo) {
        soloAdmin(p);
        String unidad = switch (periodo) {
            case "semana" -> "week";
            case "anio" -> "year";
            case "mes" -> "month";
            default -> throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El periodo debe ser semana, mes o anio.");
        };
        String desde = inicio(unidad);
        List<Map<String, Object>> filas = db.queryForList("""
                select pa.nombre, pa.slug, count(pe.id) pedidos, coalesce(sum(pe.subtotal), 0) ventas, coalesce(sum(pe.comision), 0) comision,
                       coalesce(sum(pe.subtotal - pe.comision + pe.despacho), 0) a_pagar
                from emprendulce.pastelerias pa
                left join emprendulce.pedidos pe on pe.pasteleria_id = pa.id and %s and pe.creado_en >= %s
                group by pa.id having count(pe.id) > 0 order by ventas desc""".formatted(VENTA, desde), Map.of());
        List<Map<String, Object>> categorias = db.queryForList("""
                select coalesce(ca.nombre, 'Packs sorpresa') categoria, sum(pi.cantidad * pi.precio_unitario) ventas
                from emprendulce.pedido_items pi
                join emprendulce.pedidos pe on pe.id = pi.pedido_id
                left join emprendulce.productos pr on pr.id = pi.producto_id
                left join emprendulce.categorias ca on ca.id = pr.categoria_id
                where %s and pe.creado_en >= %s
                group by 1 order by 2 desc""".formatted(VENTA, desde), Map.of());
        long total = categorias.stream().mapToLong(c -> num(c.get("ventas"))).sum();
        List<Map<String, Object>> conPorcentaje = categorias.stream().map(c -> Map.<String, Object>of(
                "categoria", c.get("categoria"), "ventas", num(c.get("ventas")),
                "porcentaje", total == 0 ? 0 : Math.round(num(c.get("ventas")) * 100.0 / total))).toList();
        return Map.of("periodo", periodo, "pastelerias", filas, "categorias", conPorcentaje,
                "totales", Map.of("ventas", filas.stream().mapToLong(f -> num(f.get("ventas"))).sum(),
                        "comision", filas.stream().mapToLong(f -> num(f.get("comision"))).sum(),
                        "aPagar", filas.stream().mapToLong(f -> num(f.get("a_pagar"))).sum()));
    }

    static long num(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }

    static void soloAdmin(Persona p) {
        if (!p.esAdmin()) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Esta parte es solo para el administrador.");
    }
}
