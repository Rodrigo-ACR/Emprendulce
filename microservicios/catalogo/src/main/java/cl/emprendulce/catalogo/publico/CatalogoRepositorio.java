package cl.emprendulce.catalogo.publico;

import cl.emprendulce.catalogo.comun.Estrellas;
import cl.emprendulce.catalogo.publico.Vistas.*;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Consultas del catálogo público, en SQL directo (con PostGIS para las distancias).
 * Todos los valores van como parámetros (:nombre), nunca pegados al SQL: así no hay inyección.
 */
@Repository
public class CatalogoRepositorio {

    private static final Logger log = LoggerFactory.getLogger(CatalogoRepositorio.class);

    private final NamedParameterJdbcTemplate db;

    public CatalogoRepositorio(NamedParameterJdbcTemplate db) {
        this.db = db;
    }

    /** Las 6 categorías (tortas, pasteles, cupcakes...). */
    public List<Categoria> categorias() {
        return db.query("select id, nombre, slug, icono from catalogo.categorias order by id",
                (r, i) -> new Categoria(r.getInt("id"), r.getString("nombre"), r.getString("slug"), r.getString("icono")));
    }

    /** Los alérgenos (gluten, lactosa, huevo...). */
    public List<Alergeno> alergenos() {
        return db.query("select id, nombre from catalogo.alergenos order by id",
                (r, i) -> new Alergeno(r.getInt("id"), r.getString("nombre")));
    }

    /**
     * Busca productos con los filtros. Pide uno más de lo que muestra para saber si hay otra página.
     * Cada filtro que viene suma su condición al WHERE; los que no vienen no se usan.
     */
    public Pagina buscar(Filtros f) {
        MapSqlParameterSource p = new MapSqlParameterSource();
        StringBuilder sql = new StringBuilder(SELECT_TARJETA);
        boolean hayPunto = f.lat() != null;
        p.addValue("lat", hayPunto ? f.lat() : 0.0).addValue("lng", hayPunto ? f.lng() : 0.0).addValue("hayPunto", hayPunto);

        // Texto: búsqueda en español por palabras, o que el nombre del producto o la pastelería lo contenga
        if (f.q() != null) {
            sql.append(" and (to_tsvector('spanish', pr.nombre || ' ' || coalesce(pr.descripcion, '')) @@ plainto_tsquery('spanish', :q)"
                    + " or pr.nombre ilike :qLike escape '\\' or pa.nombre ilike :qLike escape '\\')");
            p.addValue("q", f.q()).addValue("qLike", "%" + escaparLike(f.q()) + "%");
        }
        // "Veganos" y "Sin gluten" son categorías de dieta: muestran todo lo marcado así, esté en la categoría que esté
        if ("veganos".equals(f.categoria())) sql.append(" and (c.slug = 'veganos' or pr.es_vegano)");
        else if ("sin-gluten".equals(f.categoria())) sql.append(" and (c.slug = 'sin-gluten' or pr.sin_gluten)");
        else if (f.categoria() != null) { sql.append(" and c.slug = :cat"); p.addValue("cat", f.categoria()); }
        if (Boolean.TRUE.equals(f.vegano())) sql.append(" and pr.es_vegano");
        if (Boolean.TRUE.equals(f.sinGluten())) sql.append(" and pr.sin_gluten");
        if (hayPunto && f.km() != null) {
            sql.append(" and ST_DWithin(pa.ubicacion, ST_MakePoint(:lng, :lat)::geography, :metros)");
            p.addValue("metros", f.km() * 1000);
        }
        sql.append(GROUP_TARJETA);
        if (f.precioMax() != null) { sql.append(" having min(t.precio) <= :precioMax"); p.addValue("precioMax", f.precioMax()); }

        // Orden: el valor que llega se compara con una lista fija, nunca se pega al SQL
        sql.append(switch (f.orden() == null ? "" : f.orden()) {
            case "precio_asc" -> " order by precio_desde asc, pr.nombre";
            case "precio_desc" -> " order by precio_desde desc, pr.nombre";
            case "cercania" -> hayPunto ? " order by distancia asc nulls last" : " order by pa.promedio_estrellas desc";
            case "estrellas" -> " order by pa.promedio_estrellas desc, pa.total_resenas desc, pr.nombre";
            default -> " order by pa.verificada desc, pa.promedio_estrellas desc, pr.creado_en desc";
        });
        sql.append(" limit :lim offset :off");
        p.addValue("lim", f.tamano() + 1).addValue("off", f.pagina() * f.tamano());

        List<TarjetaProducto> lista = db.query(sql.toString(), p, this::tarjeta);
        boolean hayMas = lista.size() > f.tamano();
        return new Pagina(hayMas ? lista.subList(0, f.tamano()) : lista, hayMas);
    }

    /** Detalle de un producto visible: datos, tamaños, alérgenos y su pastelería. */
    public Optional<DetalleProducto> detalle(UUID id) {
        var filas = db.query("""
                select pr.*, c.id cat_id, c.nombre cat_nombre, c.slug cat_slug, c.icono cat_icono,
                       pa.nombre pa_nombre, pa.slug pa_slug, pa.verificada, pa.promedio_estrellas, pa.total_resenas, pa.nivel
                from catalogo.productos pr
                join catalogo.categorias c on c.id = pr.categoria_id
                join catalogo.pastelerias pa on pa.id = pr.pasteleria_id and pa.estado = 'activa'
                where pr.id = :id and pr.visible and pr.eliminado_en is null""",
                new MapSqlParameterSource("id", id), (r, i) -> new Object[] {
                        r.getString("nombre"), r.getString("descripcion"), r.getString("foto"),
                        new Categoria(r.getInt("cat_id"), r.getString("cat_nombre"), r.getString("cat_slug"), r.getString("cat_icono")),
                        r.getBoolean("es_vegano"), r.getBoolean("sin_gluten"), r.getBoolean("personalizable"), r.getInt("dias_anticipo"),
                        resumen(r, "pa_nombre", "pa_slug"), r.getString("slug")});
        if (filas.isEmpty()) return Optional.empty();
        Object[] f = filas.get(0);
        return Optional.of(new DetalleProducto(id.toString(), (String) f[0], (String) f[9], (String) f[1], (String) f[2], (Categoria) f[3],
                (boolean) f[4], (boolean) f[5], (boolean) f[6], (int) f[7], tamanos(id), alergenosDe(id), (PasteleriaResumen) f[8],
                resenasDe(id), fotosDe(id, (String) f[2]), disponibilidadDelProducto(id)));
    }

    /** Instagram y WhatsApp públicos de la pastelería ({null, null} si no tiene o falta el archivo 23). */
    private String[] contacto(UUID pasteleria) {
        try {
            return db.queryForObject("select instagram, whatsapp from catalogo.pastelerias where id = :pa", Map.of("pa", pasteleria),
                    (r, i) -> new String[] {r.getString(1), r.getString(2)});
        } catch (org.springframework.dao.DataAccessException e) {
            return new String[] {null, null};
        }
    }

    /** Disponibilidad de la pastelería de un producto (para avisar en la página del producto). */
    private Disponibilidad disponibilidadDelProducto(UUID producto) {
        UUID pa = db.queryForObject("select pasteleria_id from catalogo.productos where id = :id", Map.of("id", producto), UUID.class);
        return disponibilidad(pa);
    }

    /**
     * Si la pastelería está pausada y sus próximos días cerrados (de hoy en adelante, hora de Chile).
     * Si la base todavía no tiene el archivo 23, responde "abierta" en vez de fallar.
     */
    public Disponibilidad disponibilidad(UUID pasteleria) {
        try {
            var p = new MapSqlParameterSource("pa", pasteleria);
            Object[] pausa = db.queryForObject("select pausada, mensaje_pausa from catalogo.pastelerias where id = :pa", p,
                    (r, i) -> new Object[] {r.getBoolean("pausada"), r.getString("mensaje_pausa")});
            List<DiaCerrado> cerrados = db.query("""
                    select desde::text, hasta::text, motivo from catalogo.dias_cerrados
                    where pasteleria_id = :pa and hasta >= (now() at time zone 'America/Santiago')::date
                    order by desde limit 5""", p, (r, i) -> new DiaCerrado(r.getString(1), r.getString(2), r.getString(3)));
            return new Disponibilidad((boolean) pausa[0], (String) pausa[1], cerrados);
        } catch (org.springframework.dao.DataAccessException e) {
            log.warn("No se pudo leer la disponibilidad (¿falta el archivo 23?): {}", e.getMessage());
            return new Disponibilidad(false, null, List.of());
        }
    }

    /**
     * Todas las fotos del producto para la galería: la principal primero y después las de más, en su orden.
     * Si las fotos de más no se pueden leer (por ejemplo, si falta correr el archivo 21 en la base), se muestra
     * solo la principal y se avisa en el log: la página del producto nunca se cae por la galería.
     */
    private List<String> fotosDe(UUID id, String principal) {
        List<String> todas = new ArrayList<>();
        if (principal != null && !principal.isBlank()) todas.add(principal);
        try {
            todas.addAll(db.queryForList("select foto from archivos.producto_fotos where producto_id = :id order by orden",
                    new MapSqlParameterSource("id", id), String.class));
        } catch (org.springframework.dao.DataAccessException e) {
            log.warn("No se pudieron leer las fotos de más del producto {} (¿falta el archivo 21 en la base?): {}", id, e.getMostSpecificCause().getMessage());
        }
        return todas;
    }

    /** Cuántas reseñas de un producto se muestran en su página. */
    static final int RESENAS_POR_PRODUCTO = 6;

    /**
     * Reseñas publicadas de un producto.
     * 1. Promedio y total (solo las de este producto, no las de toda la pastelería).
     * 2. Las últimas 6, con el primer nombre de quien la escribió (no se muestra el apellido).
     */
    private ResenasProducto resenasDe(UUID id) {
        var p = new MapSqlParameterSource("id", id);
        // 1. Promedio y total
        Object[] resumen = db.queryForObject("""
                select coalesce(round(avg(estrellas)::numeric, 1), 0) promedio, count(*) total
                from catalogo.resenas where producto_id = :id and estado = 'publicada'""", p,
                (r, i) -> new Object[] {r.getDouble("promedio"), r.getInt("total")});
        double promedio = (double) resumen[0];
        int total = (int) resumen[1];
        // 2. Las últimas
        var dia = DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.of("es", "CL"));   // igual que en el perfil
        List<Resena> ultimas = db.query("""
                select r.id::text id, r.estrellas, r.texto, split_part(u.nombre, ' ', 1) autora, r.creado_en, u.avatar->>'avatar' avatar, u.avatar->>'colores' colores, r.respuesta
                from catalogo.resenas r join usuarios.usuarios u on u.id = r.clienta_id
                where r.producto_id = :id and r.estado = 'publicada'
                order by r.creado_en desc""" + " limit " + RESENAS_POR_PRODUCTO, p,
                (r, i) -> new Resena(r.getString("id"), r.getInt("estrellas"), r.getString("texto"), r.getString("autora"),
                        r.getObject("creado_en", java.time.OffsetDateTime.class).format(dia), avatar(r.getString("avatar")),
                        colores(r.getString("colores")), r.getString("respuesta")));
        return new ResenasProducto(promedio, total, Estrellas.color(promedio, total), ultimas);
    }

    /** Cuántos productos de la misma pastelería salen en el carrusel. */
    static final int MISMA_PASTELERIA_MAXIMO = 12;

    /** Otros productos de la misma pastelería (sin el que se está viendo), los más reseñados primero. */
    public List<TarjetaProducto> deLaMismaPasteleria(UUID id) {
        var p = new MapSqlParameterSource("id", id).addValue("hayPunto", false).addValue("lat", 0.0).addValue("lng", 0.0)
                .addValue("maximo", MISMA_PASTELERIA_MAXIMO);
        // (los textos van unidos con un espacio al inicio: los bloques de texto de Java no guardan los espacios de las puntas)
        return db.query(SELECT_TARJETA + " " + """
                and pr.pasteleria_id = (select pasteleria_id from catalogo.productos where id = :id) and pr.id <> :id"""
                + GROUP_TARJETA + " " + """
                order by (select count(*) from catalogo.resenas re where re.producto_id = pr.id and re.estado = 'publicada') desc,
                          pr.creado_en desc limit :maximo""", p, this::tarjeta);
    }

    /**
     * Productos parecidos: de la misma categoría pero de OTRAS pastelerías (las de la misma ya tienen su carrusel).
     * Van las pastelerías mejor evaluadas primero. Por páginas, para el botón "Ver más".
     * Pide uno más de los que muestra para saber si hay otra página.
     */
    public Pagina similares(UUID id, int pagina, int tamano) {
        int t = Math.min(Math.max(tamano, 1), 12);
        int pg = Math.max(pagina, 0);
        var p = new MapSqlParameterSource("id", id).addValue("hayPunto", false).addValue("lat", 0.0).addValue("lng", 0.0)
                .addValue("limite", t + 1).addValue("desde", pg * t);
        List<TarjetaProducto> lista = db.query(SELECT_TARJETA + " " + """
                and pr.categoria_id = (select categoria_id from catalogo.productos where id = :id)
                and pr.pasteleria_id <> (select pasteleria_id from catalogo.productos where id = :id)"""
                + GROUP_TARJETA + " " + """
                order by pa.promedio_estrellas desc, pa.total_resenas desc, pr.id
                 limit :limite offset :desde""", p, this::tarjeta);
        boolean hayMas = lista.size() > t;
        return new Pagina(hayMas ? lista.subList(0, t) : lista, hayMas);
    }

    /**
     * Detalle de un producto a partir de su dirección legible: /p/dona-rosa/galletas-de-avena.
     * Busca el id con los dos nombres cortos y después arma el mismo detalle de siempre.
     */
    public Optional<DetalleProducto> detallePorSlugs(String pasteleria, String producto) {
        List<UUID> ids = db.query("""
                select pr.id from catalogo.productos pr
                join catalogo.pastelerias pa on pa.id = pr.pasteleria_id and pa.estado = 'activa'
                where pa.slug = :pa and pr.slug = :pr and pr.visible and pr.eliminado_en is null""",
                new MapSqlParameterSource("pa", pasteleria).addValue("pr", producto), (r, i) -> r.getObject("id", UUID.class));
        return ids.isEmpty() ? Optional.empty() : detalle(ids.get(0));
    }

    /** Tamaños de un producto, del más barato al más caro. */
    public List<Tamano> tamanos(UUID producto) {
        return db.query("select id, nombre, porciones, precio from catalogo.tamanos_producto where producto_id = :id order by precio",
                new MapSqlParameterSource("id", producto),
                (r, i) -> new Tamano(r.getString("id"), r.getString("nombre"), (Integer) r.getObject("porciones"), r.getInt("precio")));
    }

    /** Alérgenos de un producto. */
    public List<Alergeno> alergenosDe(UUID producto) {
        return db.query("""
                select a.id, a.nombre from catalogo.producto_alergenos pa
                join catalogo.alergenos a on a.id = pa.alergeno_id where pa.producto_id = :id order by a.id""",
                new MapSqlParameterSource("id", producto), (r, i) -> new Alergeno(r.getInt("id"), r.getString("nombre")));
    }

    /** Perfil público de una pastelería: datos, horarios, productos visibles y las 5 reseñas más nuevas. */
    public Optional<PerfilPasteleria> perfil(String slug) {
        var p = new MapSqlParameterSource("slug", slug);
        var filas = db.query("""
                select pa.*, ST_Y(pa.ubicacion::geometry) lat, ST_X(pa.ubicacion::geometry) lng, u.avatar->>'avatar' avatar_chef, u.avatar->>'colores' colores_chef
                from catalogo.pastelerias pa left join usuarios.usuarios u on u.id = pa.usuario_id
                where pa.slug = :slug and pa.estado = 'activa'""", p, (r, i) -> r.getObject("id", UUID.class) == null ? null : new Object[] {
                r.getObject("id", UUID.class), r.getString("nombre"), r.getString("historia"), r.getString("foto_chef"),
                r.getString("foto_local"), r.getString("tema"), r.getString("direccion"), r.getString("comuna"),
                r.getBoolean("verificada"), r.getDouble("promedio_estrellas"), r.getInt("total_resenas"),
                r.getString("nivel"), r.getInt("costo_despacho"),
                r.getObject("lat") == null ? null : r.getDouble("lat"), r.getObject("lng") == null ? null : r.getDouble("lng"),
                r.getString("avatar_chef"), r.getString("colores_chef")});
        if (filas.isEmpty()) return Optional.empty();
        Object[] f = filas.get(0);
        UUID id = (UUID) f[0];
        var pid = new MapSqlParameterSource("id", id).addValue("lat", 0.0).addValue("lng", 0.0).addValue("hayPunto", false);

        List<Horario> horarios = db.query("select dia, to_char(abre, 'HH24:MI') abre, to_char(cierra, 'HH24:MI') cierra from catalogo.horarios where pasteleria_id = :id order by dia",
                pid, (r, i) -> new Horario(r.getInt("dia"), r.getString("abre"), r.getString("cierra")));
        List<TarjetaProducto> productos = db.query(SELECT_TARJETA + " and pa.id = :id" + GROUP_TARJETA + " order by pr.creado_en desc", pid, this::tarjeta);
        DateTimeFormatter dia = DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.of("es", "CL"));
        List<Resena> resenas = db.query("""
                select r.id::text id, r.estrellas, r.texto, split_part(u.nombre, ' ', 1) autora, r.creado_en, u.avatar->>'avatar' avatar, u.avatar->>'colores' colores, r.respuesta
                from catalogo.resenas r join usuarios.usuarios u on u.id = r.clienta_id
                where r.pasteleria_id = :id and r.estado = 'publicada' order by r.creado_en desc limit 5""",
                pid, (r, i) -> new Resena(r.getString("id"), r.getInt("estrellas"), r.getString("texto"), r.getString("autora"),
                        r.getObject("creado_en", java.time.OffsetDateTime.class).format(dia), avatar(r.getString("avatar")),
                        colores(r.getString("colores")), r.getString("respuesta")));

        double prom = (double) f[9];
        int total = (int) f[10];
        String[] contacto = contacto(id);   // Instagram y WhatsApp
        return Optional.of(new PerfilPasteleria((String) f[1], slug, (String) f[2], (String) f[3], (String) f[4], (String) f[5],
                (String) f[6], (String) f[7], (boolean) f[8], prom, total, Estrellas.color(prom, total), (String) f[11], (int) f[12],
                (Double) f[13], (Double) f[14], horarios, productos, resenas, f[15] == null ? "chef-mujer" : avatar((String) f[15]),
                colores((String) f[16]), contacto[0], contacto[1], disponibilidad(id)));
    }

    /**
     * Deja pasar solo nombres de avatar con forma conocida (letras, números y guiones).
     * Cualquier otra cosa se cambia por el de siempre: la web arma la ruta del dibujo con este nombre.
     */
    public static String avatar(String nombre) {
        return nombre != null && nombre.matches("^[a-z0-9-]{1,30}$") ? nombre : "usuario-11";
    }

    /** Lector de JSON para los colores del avatar. */
    private static final tools.jackson.databind.json.JsonMapper JSON = tools.jackson.databind.json.JsonMapper.builder().build();
    private static final java.util.regex.Pattern HEX = java.util.regex.Pattern.compile("^#[0-9A-Fa-f]{6}$");

    /**
     * Los colores cambiados del avatar, leídos del JSON guardado.
     * Solo pasan pares "#RRGGBB": "#RRGGBB" (máximo 40); si algo viene raro, se devuelve vacío y el avatar sale con sus colores.
     */
    public static java.util.Map<String, String> colores(String json) {
        java.util.Map<String, String> limpio = new java.util.TreeMap<>();
        if (json == null || json.isBlank()) return limpio;
        try {
            java.util.Map<?, ?> m = JSON.readValue(json, java.util.Map.class);
            for (var e : m.entrySet()) {
                if (limpio.size() >= 40) break;
                if (e.getKey() instanceof String a && e.getValue() instanceof String b && HEX.matcher(a).matches() && HEX.matcher(b).matches()) {
                    limpio.put(a.toUpperCase(java.util.Locale.ROOT), b.toUpperCase(java.util.Locale.ROOT));
                }
            }
        } catch (RuntimeException e) {
            return new java.util.TreeMap<>();   // JSON dañado: sin colores
        }
        return limpio;
    }

    /** Pastelerías activas; si viene un punto, con su distancia y ordenadas de la más cercana. */
    public List<TarjetaPasteleria> pastelerias(Double lat, Double lng, Double km) {
        boolean hayPunto = lat != null && lng != null;
        var p = new MapSqlParameterSource("lat", hayPunto ? lat : 0.0).addValue("lng", hayPunto ? lng : 0.0)
                .addValue("metros", (km == null ? 50 : Math.min(km, 50)) * 1000);
        String sql = """
                select pa.nombre, pa.slug, pa.comuna, pa.verificada, pa.promedio_estrellas, pa.total_resenas, pa.nivel,
                       coalesce(pa.foto_local, pa.foto_chef) foto,
                       ST_Y(pa.ubicacion::geometry) lat, ST_X(pa.ubicacion::geometry) lng,
                       %s distancia,
                       (select count(*) from catalogo.productos pr where pr.pasteleria_id = pa.id and pr.visible and pr.eliminado_en is null) productos
                from catalogo.pastelerias pa where pa.estado = 'activa' %s
                order by %s""".formatted(
                hayPunto ? "round((ST_Distance(pa.ubicacion, ST_MakePoint(:lng, :lat)::geography) / 1000)::numeric, 1)" : "null::numeric",
                hayPunto ? "and ST_DWithin(pa.ubicacion, ST_MakePoint(:lng, :lat)::geography, :metros)" : "",
                hayPunto ? "distancia" : "pa.verificada desc, pa.promedio_estrellas desc");
        return db.query(sql, p, (r, i) -> new TarjetaPasteleria(r.getString("nombre"), r.getString("slug"), r.getString("comuna"),
                r.getBoolean("verificada"), r.getDouble("promedio_estrellas"), r.getInt("total_resenas"),
                Estrellas.color(r.getDouble("promedio_estrellas"), r.getInt("total_resenas")), r.getString("nivel"),
                r.getObject("distancia") == null ? null : r.getDouble("distancia"), r.getInt("productos"), r.getString("foto"),
                r.getObject("lat") == null ? null : r.getDouble("lat"), r.getObject("lng") == null ? null : r.getDouble("lng")));
    }

    /** Cuántas pastelerías salen en las vitrinas de la portada y cuántos productos de cada una. */
    static final int VITRINAS_MAXIMO = 10;
    static final int PRODUCTOS_POR_VITRINA = 3;

    /**
     * Vitrinas de la portada: pastelerías activas que tienen productos, cada una con hasta 3.
     * 1. Elige las pastelerías (si hay punto, solo las que están a menos de km) y calcula "del momento":
     *    reseñas publicadas de 4 o 5 estrellas en los últimos 30 días.
     * 2. Orden: la del momento primero; después la más cercana (si hay punto) o la mejor evaluada.
     * 3. Trae los productos de esas pastelerías, hasta 3 por cada una (los más reseñados y luego los más nuevos).
     */
    public List<Vitrina> vitrinas(Double lat, Double lng, Double km) {
        boolean hayPunto = lat != null && lng != null;
        var p = new MapSqlParameterSource("lat", hayPunto ? lat : 0.0).addValue("lng", hayPunto ? lng : 0.0)
                .addValue("hayPunto", hayPunto).addValue("metros", (km == null ? 50 : Math.min(km, 50)) * 1000)
                .addValue("maximo", VITRINAS_MAXIMO);
        // 1. Las pastelerías, con su puntaje "del momento" y cuántos productos tienen
        record Fila(String id, Vitrina v, int puntaje) {}
        List<Fila> filas = db.query("""
                select pa.id::text id, pa.nombre, pa.slug, coalesce(pa.foto_local, pa.foto_chef) foto, pa.direccion, pa.comuna,
                       pa.verificada, pa.promedio_estrellas, pa.total_resenas, pa.nivel,
                       case when :hayPunto then round((ST_Distance(pa.ubicacion, ST_MakePoint(:lng, :lat)::geography) / 1000)::numeric, 1) end distancia,
                       (select count(*) from catalogo.resenas re where re.pasteleria_id = pa.id and re.estado = 'publicada'
                          and re.estrellas >= 4 and re.creado_en > now() - interval '30 days') puntaje,
                       (select count(*) from catalogo.productos pr where pr.pasteleria_id = pa.id
                          and pr.visible and pr.eliminado_en is null) productos
                from catalogo.pastelerias pa
                where pa.estado = 'activa'
                  and (not :hayPunto or ST_DWithin(pa.ubicacion, ST_MakePoint(:lng, :lat)::geography, :metros))
                  and exists (select 1 from catalogo.productos pr where pr.pasteleria_id = pa.id and pr.visible and pr.eliminado_en is null)
                order by case when :hayPunto then ST_Distance(pa.ubicacion, ST_MakePoint(:lng, :lat)::geography) end,
                         pa.promedio_estrellas desc, pa.nombre
                limit :maximo""", p, (r, i) -> new Fila(r.getString("id"), new Vitrina(r.getString("nombre"), r.getString("slug"),
                r.getString("foto"), r.getString("direccion"), r.getString("comuna"), r.getBoolean("verificada"),
                r.getDouble("promedio_estrellas"), r.getInt("total_resenas"),
                Estrellas.color(r.getDouble("promedio_estrellas"), r.getInt("total_resenas")), r.getString("nivel"),
                r.getObject("distancia") == null ? null : r.getDouble("distancia"), false, r.getInt("productos"), List.of()),
                r.getInt("puntaje")));
        if (filas.isEmpty()) return List.of();

        // 2. La del momento: la de más reseñas buenas recientes; si empatan, la de mejor promedio (y si nadie tiene, la mejor evaluada)
        Fila momento = filas.stream()
                .max(java.util.Comparator.comparingInt(Fila::puntaje).thenComparingDouble(f -> f.v().promedio())
                        .thenComparing(f -> f.v().nombre(), java.util.Comparator.reverseOrder()))
                .orElseThrow();

        // 3. Hasta 3 productos por pastelería, en una sola consulta (row_number cuenta los productos dentro de cada pastelería)
        p.addValue("ids", filas.stream().map(f -> java.util.UUID.fromString(f.id())).toList())
         .addValue("porVitrina", PRODUCTOS_POR_VITRINA);
        Map<String, List<TarjetaProducto>> productos = new java.util.HashMap<>();
        db.query("""
                select * from (
                  select x.*, row_number() over (partition by x.pa_id order by x.resenas desc, x.creado_en desc) n
                  from (""" + SELECT_TARJETA.replace("select pr.id,", "select pa.id::text pa_id, " +
                        "(select count(*) from catalogo.resenas re where re.producto_id = pr.id and re.estado = 'publicada') resenas, pr.id,")
                        + " and pa.id in (:ids)" + GROUP_TARJETA + """
                  ) x
                ) y where n <= :porVitrina order by pa_id, n""", p,
                (org.springframework.jdbc.core.RowCallbackHandler) r ->
                        productos.computeIfAbsent(r.getString("pa_id"), k -> new java.util.ArrayList<>()).add(tarjeta(r, 0)));

        // 4. Arma la lista final: la del momento primero, el resto en el orden de la consulta
        List<Vitrina> salida = new java.util.ArrayList<>();
        for (Fila f : filas) {
            Vitrina v = f.v();
            Vitrina lista = new Vitrina(v.nombre(), v.slug(), v.foto(), v.direccion(), v.comuna(), v.verificada(), v.promedio(),
                    v.totalResenas(), v.colorEstrellas(), v.nivel(), v.distanciaKm(), f == momento, v.totalProductos(),
                    productos.getOrDefault(f.id(), List.of()));
            if (f == momento) salida.add(0, lista); else salida.add(lista);
        }
        return salida;
    }

    /**
     * Packs sorpresa vigentes a menos de km del punto, del más cercano al más lejano.
     * Trae la dirección de retiro (la misma que la pastelería muestra en su perfil público)
     * y la hora límite en hora de Chile ("2026-12-26T22:00-03:00"), para que nadie la lea como UTC.
     */
    public List<Pack> packs(double lat, double lng, double km) {
        var p = new MapSqlParameterSource("lat", lat).addValue("lng", lng).addValue("metros", Math.min(km, 50) * 1000);
        return db.query("""
                select v.id, v.titulo, v.descripcion, v.precio_original, v.precio, v.disponibles, v.retiro_hasta, v.nivel,
                       round((ST_Distance(v.ubicacion, ST_MakePoint(:lng, :lat)::geography) / 1000)::numeric, 1) distancia,
                       v.pasteleria, pa.slug, pa.direccion, pa.comuna
                from merma.v_packs_vigentes v join catalogo.pastelerias pa on pa.id = v.pasteleria_id
                where ST_DWithin(v.ubicacion, ST_MakePoint(:lng, :lat)::geography, :metros)
                order by distancia""", p,
                (r, i) -> new Pack(r.getString("id"), r.getString("titulo"), r.getString("descripcion"), r.getInt("precio_original"),
                        r.getInt("precio"), r.getInt("disponibles"), horaChile(r.getObject("retiro_hasta", java.time.OffsetDateTime.class)),
                        r.getDouble("distancia"), r.getString("pasteleria"), r.getString("slug"), r.getString("nivel"),
                        r.getString("direccion"), r.getString("comuna")));
    }

    /** La misma hora, escrita con la zona de Chile (considera el horario de verano). */
    static String horaChile(java.time.OffsetDateTime t) {
        return t.atZoneSameInstant(java.time.ZoneId.of("America/Santiago")).toOffsetDateTime().toString();
    }

    // ----- Piezas de SQL que se repiten: la tarjeta de producto con su precio más bajo -----
    private static final String SELECT_TARJETA = """
            select pr.id, pr.nombre, pr.slug, pr.foto, pr.es_vegano, pr.sin_gluten, pr.creado_en, c.slug categoria, c.icono,
                   min(t.precio) precio_desde, pa.nombre pa_nombre, pa.slug pa_slug, pa.verificada,
                   pa.promedio_estrellas, pa.total_resenas, pa.nivel,
                   case when :hayPunto then round((ST_Distance(pa.ubicacion, ST_MakePoint(:lng, :lat)::geography) / 1000)::numeric, 1) end distancia
            from catalogo.productos pr
            join catalogo.pastelerias pa on pa.id = pr.pasteleria_id and pa.estado = 'activa'
            join catalogo.categorias c on c.id = pr.categoria_id
            join catalogo.tamanos_producto t on t.producto_id = pr.id
            where pr.visible and pr.eliminado_en is null""";
    private static final String GROUP_TARJETA = " group by pr.id, c.id, pa.id";

    // ---------------------------------------------------------------- Favoritos

    /** Máximo de favoritos por persona (para que nadie llene la tabla). */
    public static final int MAXIMO_FAVORITOS = 200;

    /** Mis favoritos como tarjetas: solo productos visibles de pastelerías activas, los más nuevos primero. */
    public List<TarjetaProducto> favoritos(UUID usuario) {
        var p = new MapSqlParameterSource("u", usuario).addValue("lat", 0.0).addValue("lng", 0.0).addValue("hayPunto", false);
        return db.query(SELECT_TARJETA + " and pr.id in (select f.producto_id from catalogo.favoritos f where f.usuario_id = :u)"
                + GROUP_TARJETA + " order by (select f.creado_en from catalogo.favoritos f where f.usuario_id = :u and f.producto_id = pr.id) desc",
                p, this::tarjeta);
    }

    /** Los ids de mis favoritos (para los corazones). */
    public List<String> idsFavoritos(UUID usuario) {
        return db.queryForList("select producto_id::text from catalogo.favoritos where usuario_id = :u", Map.of("u", usuario), String.class);
    }

    /**
     * Agrega un favorito.
     * 1. El producto tiene que existir y verse en la tienda (si no, "no existe").
     * 2. Máximo 200 por persona. Si ya estaba, no hace nada.
     */
    public void agregarFavorito(UUID usuario, UUID producto) {
        Integer existe = db.queryForObject("""
                select count(*) from catalogo.productos pr join catalogo.pastelerias pa on pa.id = pr.pasteleria_id and pa.estado = 'activa'
                where pr.id = :p and pr.visible and pr.eliminado_en is null""", Map.of("p", producto), Integer.class);
        if (existe == null || existe == 0) throw new cl.emprendulce.catalogo.comun.ErrorNegocio(org.springframework.http.HttpStatus.NOT_FOUND, "Ese producto no existe.");
        Integer cuantos = db.queryForObject("select count(*) from catalogo.favoritos where usuario_id = :u", Map.of("u", usuario), Integer.class);
        if (cuantos != null && cuantos >= MAXIMO_FAVORITOS) {
            throw new cl.emprendulce.catalogo.comun.ErrorNegocio(org.springframework.http.HttpStatus.BAD_REQUEST, "Puedes tener hasta 200 favoritos.");
        }
        db.update("insert into catalogo.favoritos (usuario_id, producto_id) values (:u, :p) on conflict do nothing",
                new MapSqlParameterSource("u", usuario).addValue("p", producto));
    }

    /** Quita un favorito (si no estaba, no pasa nada). */
    public void quitarFavorito(UUID usuario, UUID producto) {
        db.update("delete from catalogo.favoritos where usuario_id = :u and producto_id = :p", new MapSqlParameterSource("u", usuario).addValue("p", producto));
    }

    /** Convierte una fila en tarjeta de producto. */
    private TarjetaProducto tarjeta(ResultSet r, int i) throws SQLException {
        return new TarjetaProducto(r.getString("id"), r.getString("nombre"), r.getString("slug"), r.getString("foto"), r.getString("categoria"),
                r.getString("icono"), r.getBoolean("es_vegano"), r.getBoolean("sin_gluten"), r.getInt("precio_desde"),
                r.getObject("distancia") == null ? null : r.getDouble("distancia"), resumen(r, "pa_nombre", "pa_slug"));
    }

    /** Arma el resumen de la pastelería (nombre, estrellas y su color) desde una fila. */
    private static PasteleriaResumen resumen(ResultSet r, String colNombre, String colSlug) throws SQLException {
        double prom = r.getDouble("promedio_estrellas");
        int total = r.getInt("total_resenas");
        return new PasteleriaResumen(r.getString(colNombre), r.getString(colSlug), r.getBoolean("verificada"), prom, total,
                Estrellas.color(prom, total), r.getString("nivel"));
    }

    /** Escapa % y _ para que se busquen como letras y no como comodines del LIKE. */
    static String escaparLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
