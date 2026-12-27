package cl.emprendulce.produccion.merma;

import cl.emprendulce.produccion.comun.ErrorNegocio;
import cl.emprendulce.produccion.comun.Persona;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Merma Cero: lo que sobró del día se arma en packs sorpresa con descuento.
 *
 * Reglas (las mismas que revisa la base en merma.packs_merma):
 *  - Lo que sobró se reparte en partes iguales entre los packs (lo que no alcanza a repartirse queda fuera).
 *  - El precio del pack es menor al original: se sugiere 60 % de descuento y se acepta desde 20 %.
 *  - Se retira hoy, hasta la hora que elija la pastelería (21:00 si no elige), al menos 30 minutos después de ahora.
 *  - Los kilos salvados se estiman en 150 g por unidad o porción.
 */
@Service
public class MermaCero {

    static final ZoneId CHILE = ZoneId.of("America/Santiago");
    static final BigDecimal KG_POR_UNIDAD = new BigDecimal("0.15");
    static final int MAX_PACKS = 20;

    private final NamedParameterJdbcTemplate db;

    public MermaCero(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    // ---------- Lo que llega y lo que se responde ----------

    /** Lo que sobró de un producto. */
    public record Sobra(UUID productoId, int cantidad) {}

    /** Un producto para elegir lo que sobró: su precio más bajo y cuánto se horneó hoy (para ordenarlos). */
    public record Producto(UUID productoId, String nombre, String categoria, String icono, String foto, int precio, int horneadosHoy) {}

    /** Un pack publicado. vendidos = cantidad - disponibles; vigente = se puede comprar todavía. */
    public record Pack(UUID id, String titulo, String descripcion, int precioOriginal, int precio, int cantidad, int disponibles,
                       int vendidos, OffsetDateTime retiroHasta, OffsetDateTime creadoEn, boolean vigente) {}

    /** Pantalla de Merma Cero: kilos salvados, nivel de la pastelería, productos y packs de los últimos 7 días. */
    public record Hoy(double kgSalvados, String nivel, List<Producto> productos, List<Pack> packs) {}

    /** Cómo queda un pack antes de publicarlo. */
    public record LineaPack(String nombre, int cantidad) {}

    public record VistaPrevia(List<LineaPack> porPack, String descripcion, int packs, int precioOriginal, int precioSugerido,
                              int descuentoSugerido, double kgPorPack, List<String> fueraDelReparto) {}

    // ---------- Lo que se puede hacer ----------

    /** Arma la pantalla de Merma Cero. */
    public Hoy hoy(Persona p) {
        UUID pa = soloPasteleria(p);
        BigDecimal kg = db.queryForObject("""
                select coalesce(sum((cantidad - disponibles) * kg_estimados), 0) from merma.packs_merma where pasteleria_id = :pa""",
                Map.of("pa", pa), BigDecimal.class);
        String nivel = db.queryForObject("select nivel::text from catalogo.pastelerias where id = :pa", Map.of("pa", pa), String.class);
        List<Producto> productos = db.query("""
                select pr.id, pr.nombre, c.nombre categoria, c.icono, pr.foto,
                       (select min(t.precio) from catalogo.tamanos_producto t where t.producto_id = pr.id) precio,
                       coalesce((select t.unidades from produccion.tandas t where t.producto_id = pr.id and t.pasteleria_id = :pa
                                  and t.dia = :hoy and t.hecho), 0) horneados
                from catalogo.productos pr join catalogo.categorias c on c.id = pr.categoria_id
                where pr.pasteleria_id = :pa and pr.eliminado_en is null
                  and exists (select 1 from catalogo.tamanos_producto t where t.producto_id = pr.id)
                order by horneados desc, pr.nombre""",
                new MapSqlParameterSource("pa", pa).addValue("hoy", LocalDate.now(CHILE)),
                (rs, i) -> new Producto((UUID) rs.getObject("id"), rs.getString("nombre"), rs.getString("categoria"), rs.getString("icono"), rs.getString("foto"),
                        rs.getInt("precio"), rs.getInt("horneados")));
        return new Hoy(kg == null ? 0 : kg.setScale(1, RoundingMode.HALF_UP).doubleValue(), nivel, productos, packs(pa));
    }

    /** Cómo quedarían los packs con lo que sobró (no guarda nada). */
    public VistaPrevia vistaPrevia(Persona p, List<Sobra> sobras, int packs) {
        UUID pa = soloPasteleria(p);
        return armar(pa, sobras, packs);
    }

    /**
     * Publica los packs del día. precio: el que elige la pastelería (null = el sugerido).
     * retiroHasta: "HH:mm" de hoy (null = 21:00). Devuelve el pack creado.
     */
    @Transactional
    public Pack publicar(Persona p, List<Sobra> sobras, int packs, Integer precio, String retiroHasta) {
        UUID pa = soloPasteleria(p);
        VistaPrevia v = armar(pa, sobras, packs);
        int precioFinal = precio == null ? v.precioSugerido() : precio;
        // El descuento tiene que ser real (la base también lo exige) y de al menos 20 %
        if (precioFinal <= 0 || precioFinal >= v.precioOriginal()) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El precio del pack tiene que ser menor a " + pesos(v.precioOriginal()) + ".");
        }
        if (precioFinal > v.precioOriginal() * 0.8) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "El pack tiene que tener al menos 20 % de descuento (máximo " + pesos((int) Math.floor(v.precioOriginal() * 0.8)) + ").");
        }
        ZonedDateTime ahora = ZonedDateTime.now(CHILE);
        ZonedDateTime hasta = horaDeRetiro(ahora, retiroHasta);
        UUID id = db.queryForObject("""
                insert into merma.packs_merma (pasteleria_id, titulo, descripcion, precio_original, precio, kg_estimados,
                                               cantidad, disponibles, retiro_desde, retiro_hasta)
                values (:pa, 'Pack sorpresa dulce', :d, :po, :p, :kg, :n, :n, :desde, :hasta) returning id""",
                new MapSqlParameterSource("pa", pa).addValue("d", v.descripcion()).addValue("po", v.precioOriginal())
                        .addValue("p", precioFinal).addValue("kg", BigDecimal.valueOf(v.kgPorPack())).addValue("n", packs)
                        .addValue("desde", ahora.toOffsetDateTime()).addValue("hasta", hasta.toOffsetDateTime()),
                UUID.class);
        return packs(pa).stream().filter(x -> x.id().equals(id)).findFirst().orElseThrow();
    }

    /** Saca de la venta los packs que quedan (los ya vendidos se respetan). */
    @Transactional
    public void retirar(Persona p, UUID id) {
        UUID pa = soloPasteleria(p);
        int n = db.update("update merma.packs_merma set disponibles = 0 where id = :id and pasteleria_id = :pa and disponibles > 0",
                new MapSqlParameterSource("id", id).addValue("pa", pa));
        if (n == 0) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese pack ya no está a la venta.");
    }

    // ---------- Partes internas ----------

    /** Solo pastelerías: devuelve el id de su pastelería. */
    static UUID soloPasteleria(Persona p) {
        if (p == null || !p.esPasteleria()) throw new ErrorNegocio(HttpStatus.FORBIDDEN, "Esto es solo para pastelerías.");
        return p.pasteleriaId();
    }

    /** Packs de los últimos 7 días, del más nuevo al más antiguo. */
    private List<Pack> packs(UUID pa) {
        return db.query("""
                select id, titulo, descripcion, precio_original, precio, cantidad, disponibles, retiro_hasta, creado_en,
                       (disponibles > 0 and retiro_hasta > now()) vigente
                from merma.packs_merma where pasteleria_id = :pa and creado_en > now() - interval '7 days'
                order by creado_en desc limit 30""",
                Map.of("pa", pa),
                (rs, i) -> new Pack((UUID) rs.getObject("id"), rs.getString("titulo"), rs.getString("descripcion"), rs.getInt("precio_original"),
                        rs.getInt("precio"), rs.getInt("cantidad"), rs.getInt("disponibles"), rs.getInt("cantidad") - rs.getInt("disponibles"),
                        rs.getObject("retiro_hasta", OffsetDateTime.class), rs.getObject("creado_en", OffsetDateTime.class), rs.getBoolean("vigente")));
    }

    /**
     * Reparte lo que sobró entre los packs y calcula precios y kilos.
     * Revisa que cada producto sea de la pastelería y que alcance para al menos una unidad por pack.
     */
    VistaPrevia armar(UUID pa, List<Sobra> sobras, int packs) {
        if (packs < 1 || packs > MAX_PACKS) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Elige entre 1 y " + MAX_PACKS + " packs.");
        if (sobras == null || sobras.isEmpty()) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Cuéntanos qué te sobró.");
        // Junta cantidades si el mismo producto viene dos veces
        Map<UUID, Integer> cantidades = new LinkedHashMap<>();
        for (Sobra s : sobras) {
            if (s.productoId() == null || s.cantidad() < 0 || s.cantidad() > 500) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Revisa las cantidades.");
            if (s.cantidad() > 0) cantidades.merge(s.productoId(), s.cantidad(), Integer::sum);
        }
        if (cantidades.isEmpty()) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Cuéntanos qué te sobró.");

        // Nombre y precio más bajo de cada producto (solo los de esta pastelería)
        Map<UUID, Object[]> datos = new HashMap<>();
        db.query("""
                select pr.id, pr.nombre, min(t.precio) precio from catalogo.productos pr
                join catalogo.tamanos_producto t on t.producto_id = pr.id
                where pr.pasteleria_id = :pa and pr.eliminado_en is null and pr.id in (:ids) group by pr.id, pr.nombre""",
                new MapSqlParameterSource("pa", pa).addValue("ids", cantidades.keySet()),
                rs -> { datos.put((UUID) rs.getObject("id"), new Object[] {rs.getString("nombre"), rs.getInt("precio")}); });
        if (datos.size() != cantidades.size()) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Uno de los productos no es de tu tienda.");

        // Esta parte reparte en partes iguales; lo que no alcanza para todos los packs queda fuera
        List<LineaPack> porPack = new ArrayList<>();
        List<String> fuera = new ArrayList<>();
        int original = 0;
        int unidades = 0;
        for (var e : cantidades.entrySet()) {
            String nombre = (String) datos.get(e.getKey())[0];
            int precio = (int) datos.get(e.getKey())[1];
            int cada = e.getValue() / packs;
            int sobra = e.getValue() % packs;
            if (cada > 0) {
                porPack.add(new LineaPack(nombre, cada));
                original += cada * precio;
                unidades += cada;
            }
            if (sobra > 0) fuera.add(sobra + " " + nombre);
        }
        if (porPack.isEmpty()) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Con eso no alcanza para " + packs + " packs: prueba con menos.");
        }
        int sugerido = precioSugerido(original);
        String descripcion = String.join(", ", porPack.stream().map(l -> l.cantidad() + " " + l.nombre()).toList()) + (packs > 1 ? " por pack" : "");
        double kg = BigDecimal.valueOf(unidades).multiply(KG_POR_UNIDAD).max(new BigDecimal("0.1")).setScale(2, RoundingMode.HALF_UP).doubleValue();
        int descuento = (int) Math.round(100.0 - sugerido * 100.0 / original);
        return new VistaPrevia(porPack, descripcion, packs, original, sugerido, descuento, kg, fuera);
    }

    /**
     * Precio sugerido: 40 % del original (60 % de descuento), redondeado hacia abajo a la centena y terminado en 90.
     * En packs muy baratos, la mitad del precio. Siempre menor al original.
     */
    public static int precioSugerido(int original) {
        int s = (int) (Math.floor(original * 0.4 / 100.0) * 100) - 10;
        if (s < 490) s = (int) Math.round(original * 0.5);
        return Math.max(1, Math.min(s, original - 1));
    }

    /** Hora límite para retirar hoy: "HH:mm" o 21:00, al menos 30 minutos después de ahora. */
    static ZonedDateTime horaDeRetiro(ZonedDateTime ahora, String texto) {
        LocalTime hora;
        try {
            hora = texto == null || texto.isBlank() ? LocalTime.of(21, 0) : LocalTime.parse(texto.trim());
        } catch (DateTimeParseException e) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La hora de retiro va como 20:30.");
        }
        ZonedDateTime hasta = ahora.toLocalDate().atTime(hora).atZone(CHILE);
        if (hasta.isBefore(ahora.plusMinutes(30))) {
            throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "La hora de retiro tiene que ser al menos 30 minutos después de ahora.");
        }
        return hasta;
    }

    /** "$8.050" */
    static String pesos(int monto) {
        return "$" + String.format(java.util.Locale.forLanguageTag("es-CL"), "%,d", monto).replace(',', '.');
    }
}
