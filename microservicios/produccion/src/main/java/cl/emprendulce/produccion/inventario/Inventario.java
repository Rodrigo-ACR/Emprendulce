package cl.emprendulce.produccion.inventario;

import cl.emprendulce.produccion.comun.ErrorNegocio;
import cl.emprendulce.produccion.comun.Eventos;
import cl.emprendulce.produccion.comun.Persona;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inventario de insumos de la pastelería (solo en la app, boceto 08).
 *  - Por acabarse: stock igual o menor al mínimo.
 *  - Faltante de mañana: lo que piden las recetas de los pedidos que se entregan mañana, menos el stock.
 *  - El nivel de la barra es stock / (mínimo x 2), hasta 1 (con el doble del mínimo se ve llena).
 *  - Si un ajuste deja el stock en el mínimo o menos (y antes estaba sobre él), avisa al celular (INSUMO_POR_ACABARSE).
 */
@Service
public class Inventario {

    static final ZoneId CHILE = ZoneId.of("America/Santiago");
    static final Locale ES = Locale.forLanguageTag("es-CL");
    /** Unidades que acepta la tabla (enum unidad_medida). */
    public static final Set<String> UNIDADES = Set.of("g", "kg", "ml", "l", "unidad");
    /** Máximo de insumos por pastelería, para que nadie llene la tabla. */
    static final int MAXIMO = 200;

    private final NamedParameterJdbcTemplate db;
    private final Eventos eventos;

    public Inventario(NamedParameterJdbcTemplate db, Eventos eventos) {
        this.db = db;
        this.eventos = eventos;
    }

    // ---------- Lo que se responde ----------

    /** Un insumo. faltaManana: lo que faltaría con los pedidos de mañana (0 si alcanza). */
    public record Insumo(UUID id, String nombre, String unidad, double stock, double minimo, int costo, String venceEn,
                         boolean porAcabarse, double nivel, double faltaManana, int enRecetas) {}

    /** El inventario completo con el aviso de arriba (null si no hay nada por acabarse ni faltante). */
    public record Resumen(List<Insumo> insumos, int porAcabarse, String aviso) {}

    // ---------- Lo que se puede hacer ----------

    /** Todos los insumos: primero los por acabarse, después por nombre. */
    public Resumen ver(Persona p) {
        UUID pa = soloPasteleria(p);
        Map<UUID, Double> necesita = necesitaManana(pa);
        List<Insumo> lista = new ArrayList<>();
        db.query("""
                select i.id, i.nombre, i.unidad::text unidad, i.stock, i.stock_minimo, i.costo_unidad, i.vence_en,
                       (select count(*) from inventario.receta_items r where r.ingrediente_id = i.id)::int recetas
                from inventario.ingredientes i where i.pasteleria_id = :pa""",
                Map.of("pa", pa), rs -> {
                    UUID id = (UUID) rs.getObject("id");
                    double stock = rs.getBigDecimal("stock").doubleValue();
                    double minimo = rs.getBigDecimal("stock_minimo").doubleValue();
                    double falta = Math.max(0, necesita.getOrDefault(id, 0.0) - stock);
                    Date vence = rs.getDate("vence_en");
                    lista.add(new Insumo(id, rs.getString("nombre"), rs.getString("unidad"), stock, minimo,
                            rs.getBigDecimal("costo_unidad").setScale(0, RoundingMode.HALF_UP).intValue(),
                            vence == null ? null : vence.toLocalDate().toString(),
                            stock <= minimo, nivel(stock, minimo), redondear(falta), rs.getInt("recetas")));
                });
        lista.sort((a, b) -> a.porAcabarse() != b.porAcabarse() ? (a.porAcabarse() ? -1 : 1) : a.nombre().compareToIgnoreCase(b.nombre()));
        int bajos = (int) lista.stream().filter(Insumo::porAcabarse).count();
        return new Resumen(lista, bajos, aviso(lista));
    }

    /** Agrega un insumo nuevo. */
    @Transactional
    public UUID crear(Persona p, String nombre, String unidad, double stock, double minimo, int costo, LocalDate venceEn) {
        UUID pa = soloPasteleria(p);
        revisar(nombre, unidad);
        Integer n = db.queryForObject("select count(*) from inventario.ingredientes where pasteleria_id = :pa", Map.of("pa", pa), Integer.class);
        if (n != null && n >= MAXIMO) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Llegaste al máximo de " + MAXIMO + " insumos.");
        try {
            return db.queryForObject("""
                    insert into inventario.ingredientes (pasteleria_id, nombre, unidad, stock, stock_minimo, costo_unidad, vence_en)
                    values (:pa, :n, cast(:u as inventario.unidad_medida), :s, :m, :c, :v) returning id""",
                    parametros(pa, nombre, unidad, stock, minimo, costo, venceEn), UUID.class);
        } catch (DuplicateKeyException e) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Ya tienes un insumo llamado " + nombre.trim() + ".");
        }
    }

    /** Edita un insumo (nombre, unidad, stock, mínimo, costo y vencimiento). */
    @Transactional
    public void editar(Persona p, UUID id, String nombre, String unidad, double stock, double minimo, int costo, LocalDate venceEn) {
        UUID pa = soloPasteleria(p);
        revisar(nombre, unidad);
        try {
            int filas = db.update("""
                    update inventario.ingredientes set nombre = :n, unidad = cast(:u as inventario.unidad_medida), stock = :s,
                           stock_minimo = :m, costo_unidad = :c, vence_en = :v
                    where id = :id and pasteleria_id = :pa""",
                    parametros(pa, nombre, unidad, stock, minimo, costo, venceEn).addValue("id", id));
            if (filas == 0) throw noExiste();
        } catch (DuplicateKeyException e) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "Ya tienes un insumo llamado " + nombre.trim() + ".");
        }
    }

    /**
     * Suma o resta al stock (llegó el proveedor, se usó, se botó). Nunca queda bajo 0.
     * Devuelve el stock nuevo.
     */
    @Transactional
    public double ajustar(Persona p, UUID id, double cantidad) {
        UUID pa = soloPasteleria(p);
        if (cantidad == 0) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Indica cuánto sumar o restar.");
        var params = new MapSqlParameterSource("c", BigDecimal.valueOf(cantidad)).addValue("id", id).addValue("pa", pa);
        // 1. Lee cómo estaba (bloqueando la fila, por si se ajusta desde dos celulares a la vez)
        List<Map<String, Object>> antes = db.queryForList("""
                select stock, stock_minimo, nombre, unidad::text unidad from inventario.ingredientes
                where id = :id and pasteleria_id = :pa for update""", params);
        if (antes.isEmpty()) throw noExiste();
        double viejo = ((BigDecimal) antes.get(0).get("stock")).doubleValue();
        double minimo = ((BigDecimal) antes.get(0).get("stock_minimo")).doubleValue();
        // 2. Suma o resta; el "greatest" deja 0 si se resta más de lo que hay
        double nuevo = db.queryForObject("""
                update inventario.ingredientes set stock = greatest(0, stock + :c)
                where id = :id and pasteleria_id = :pa returning stock""", params, BigDecimal.class).doubleValue();
        // 3. Recién cruzó el mínimo: aviso al celular
        if (cruzoMinimo(viejo, nuevo, minimo)) {
            eventos.publicar("INSUMO_POR_ACABARSE", p.id().toString(), Map.of(
                    "insumo", antes.get(0).get("nombre"), "stock", numero(nuevo), "unidad", unidadCorta((String) antes.get(0).get("unidad"), nuevo)));
        }
        return nuevo;
    }

    /** true si antes estaba sobre el mínimo y ahora quedó en el mínimo o menos (sin mínimo, nunca avisa). */
    public static boolean cruzoMinimo(double antes, double ahora, double minimo) {
        return minimo > 0 && antes > minimo && ahora <= minimo;
    }

    /** 2.0 -> "2"; 0.5 -> "0,5". */
    static String numero(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(ES, "%.1f", v);
    }

    /** "unidad" -> "unidades" (o "unidad" si es 1); las demás quedan igual. */
    static String unidadCorta(String unidad, double v) {
        return "unidad".equals(unidad) ? (v == 1 ? "unidad" : "unidades") : unidad;
    }

    /** Borra un insumo y lo saca de las recetas. */
    @Transactional
    public void eliminar(Persona p, UUID id) {
        UUID pa = soloPasteleria(p);
        var params = new MapSqlParameterSource("id", id).addValue("pa", pa);
        Integer n = db.queryForObject("select count(*) from inventario.ingredientes where id = :id and pasteleria_id = :pa", params, Integer.class);
        if (n == null || n == 0) throw noExiste();
        db.update("delete from inventario.receta_items where ingrediente_id = :id", params);
        db.update("delete from inventario.ingredientes where id = :id and pasteleria_id = :pa", params);
    }

    // ---------- Partes internas ----------

    /** Solo pastelerías: devuelve el id de su pastelería. */
    static UUID soloPasteleria(Persona p) {
        if (p == null || !p.esPasteleria()) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Esto es solo para pastelerías.");
        return p.pasteleriaId();
    }

    private static ErrorNegocio noExiste() {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "No encontramos ese insumo.");
    }

    /** Reglas que la base no revisa sola: nombre con letras y unidad conocida. */
    static void revisar(String nombre, String unidad) {
        if (nombre == null || nombre.isBlank()) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Ponle nombre al insumo.");
        if (!UNIDADES.contains(unidad)) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige una unidad: g, kg, ml, l o unidad.");
    }

    private static MapSqlParameterSource parametros(UUID pa, String nombre, String unidad, double stock, double minimo, int costo, LocalDate vence) {
        return new MapSqlParameterSource("pa", pa).addValue("n", nombre.trim()).addValue("u", unidad)
                .addValue("s", BigDecimal.valueOf(stock)).addValue("m", BigDecimal.valueOf(minimo))
                .addValue("c", costo).addValue("v", vence);
    }

    /**
     * Cuánto de cada insumo piden las recetas de los pedidos que se entregan mañana
     * (pagados, aceptados, en preparación o listos).
     */
    private Map<UUID, Double> necesitaManana(UUID pa) {
        Map<UUID, Double> m = new HashMap<>();
        db.query("""
                select r.ingrediente_id, sum(pi.cantidad * r.cantidad) total
                from pedidos.pedidos pe
                join pedidos.pedido_items pi on pi.pedido_id = pe.id
                join inventario.receta_items r on r.producto_id = pi.producto_id
                where pe.pasteleria_id = :pa
                  and pe.estado in ('pagado', 'aceptado', 'preparando', 'listo')
                  and (pe.entrega_programada at time zone 'America/Santiago')::date = :manana
                group by r.ingrediente_id""",
                new MapSqlParameterSource("pa", pa).addValue("manana", LocalDate.now(CHILE).plusDays(1)),
                rs -> { m.put((UUID) rs.getObject("ingrediente_id"), rs.getBigDecimal("total").doubleValue()); });
        return m;
    }

    /** Nivel de la barra, de 0 a 1. Sin mínimo: llena si hay algo. */
    public static double nivel(double stock, double minimo) {
        if (minimo <= 0) return stock > 0 ? 1 : 0;
        return Math.min(1, redondear(stock / (minimo * 2)));
    }

    /**
     * El texto del aviso: "Huevos, Manjar y Harina sin gluten. Con los pedidos de mañana te faltarían 18 huevos."
     * Null si no hay nada que avisar.
     */
    public static String aviso(List<Insumo> insumos) {
        List<String> bajos = insumos.stream().filter(Insumo::porAcabarse).map(Insumo::nombre).toList();
        Insumo falta = insumos.stream().filter(i -> i.faltaManana() > 0)
                .max((a, b) -> Double.compare(a.faltaManana() * Math.max(1, a.costo()), b.faltaManana() * Math.max(1, b.costo())))
                .orElse(null);
        if (bajos.isEmpty() && falta == null) return null;
        StringBuilder sb = new StringBuilder();
        if (!bajos.isEmpty()) sb.append(unir(bajos)).append('.');
        if (falta != null) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append("Con los pedidos de mañana te faltarían ").append(cantidad(falta.faltaManana(), falta.unidad(), falta.nombre())).append('.');
        }
        return sb.toString();
    }

    /** "A", "A y B", "A, B y C". */
    static String unir(List<String> l) {
        if (l.size() == 1) return l.get(0);
        return String.join(", ", l.subList(0, l.size() - 1)) + " y " + l.get(l.size() - 1);
    }

    /** "18 huevos", "1,5 kg de manjar". */
    static String cantidad(double v, String unidad, String nombre) {
        String n = v == Math.rint(v) ? String.valueOf((long) v) : String.format(ES, "%.1f", v);
        return "unidad".equals(unidad) ? n + " " + nombre.toLowerCase(ES) : n + " " + unidad + " de " + nombre.toLowerCase(ES);
    }

    private static double redondear(double v) {
        return Math.round(v * 100) / 100.0;
    }
}
