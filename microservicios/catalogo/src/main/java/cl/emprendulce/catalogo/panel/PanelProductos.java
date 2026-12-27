package cl.emprendulce.catalogo.panel;

import cl.emprendulce.catalogo.comun.ErrorNegocio;
import cl.emprendulce.catalogo.panel.Formularios.ProductoForm;
import cl.emprendulce.catalogo.panel.Formularios.TamanoForm;
import cl.emprendulce.catalogo.publico.CatalogoRepositorio;
import cl.emprendulce.catalogo.publico.Vistas.Alergeno;
import cl.emprendulce.catalogo.publico.Vistas.Tamano;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Crear, editar, pausar y eliminar productos de UNA pastelería.
 * Cada consulta lleva "and pasteleria_id = :pasteleria": una pastelería nunca puede tocar productos de otra.
 */
@Service
public class PanelProductos {

    private final NamedParameterJdbcTemplate db;
    private final CatalogoRepositorio catalogo;

    public PanelProductos(NamedParameterJdbcTemplate db, CatalogoRepositorio catalogo) {
        this.db = db;
        this.catalogo = catalogo;
    }

    /** Un producto en la lista del panel. promedio y resenas: sus reseñas publicadas (la app muestra las estrellas). */
    public record FilaPanel(String id, String nombre, String foto, String categoria, String icono, boolean visible,
                            boolean vegano, int precioDesde, int tamanos, double promedio, int resenas) {}

    public record Edicion(String id, String nombre, String descripcion, String foto, int categoriaId, boolean esVegano, boolean sinGluten,
                          boolean personalizable, int diasAnticipo, boolean visible, List<Tamano> tamanos, List<Integer> alergenos) {}

    /** Todos los productos de la pastelería (también los pausados), sin los eliminados. */
    public List<FilaPanel> listar(UUID pasteleria) {
        return db.query("""
                select pr.id, pr.nombre, pr.foto, c.nombre categoria, c.icono, pr.visible, pr.es_vegano,
                       coalesce(min(t.precio), 0) precio_desde, count(t.id) tamanos,
                       (select coalesce(round(avg(r.estrellas), 1), 0) from catalogo.resenas r where r.producto_id = pr.id and r.estado = 'publicada') promedio,
                       (select count(*) from catalogo.resenas r where r.producto_id = pr.id and r.estado = 'publicada') resenas
                from catalogo.productos pr
                join catalogo.categorias c on c.id = pr.categoria_id
                left join catalogo.tamanos_producto t on t.producto_id = pr.id
                where pr.pasteleria_id = :pasteleria and pr.eliminado_en is null
                group by pr.id, c.id order by pr.creado_en desc""",
                new MapSqlParameterSource("pasteleria", pasteleria),
                (r, i) -> new FilaPanel(r.getString("id"), r.getString("nombre"), r.getString("foto"), r.getString("categoria"),
                        r.getString("icono"), r.getBoolean("visible"), r.getBoolean("es_vegano"), r.getInt("precio_desde"), r.getInt("tamanos"),
                        r.getDouble("promedio"), r.getInt("resenas")));
    }

    /** Un producto propio para el formulario de edición. Si es de otra pastelería, responde como si no existiera. */
    public Edicion leer(UUID pasteleria, UUID id) {
        var filas = db.query("""
                select * from catalogo.productos where id = :id and pasteleria_id = :pasteleria and eliminado_en is null""",
                new MapSqlParameterSource("id", id).addValue("pasteleria", pasteleria),
                (r, i) -> new Edicion(r.getString("id"), r.getString("nombre"), r.getString("descripcion"), r.getString("foto"), r.getInt("categoria_id"),
                        r.getBoolean("es_vegano"), r.getBoolean("sin_gluten"), r.getBoolean("personalizable"),
                        r.getInt("dias_anticipo"), r.getBoolean("visible"), List.of(), List.of()));
        if (filas.isEmpty()) throw noExiste();
        Edicion e = filas.get(0);
        return new Edicion(e.id(), e.nombre(), e.descripcion(), e.foto(), e.categoriaId(), e.esVegano(), e.sinGluten(), e.personalizable(),
                e.diasAnticipo(), e.visible(), catalogo.tamanos(id), catalogo.alergenosDe(id).stream().map(Alergeno::id).toList());
    }

    /** Crea un producto con sus tamaños y alérgenos, todo en una transacción (o se guarda todo o nada). */
    @Transactional
    public UUID crear(UUID pasteleria, String uid, ProductoForm f) {
        auditar(uid);
        revisarCategoriaYAlergenos(f);
        UUID id = db.queryForObject("""
                insert into catalogo.productos (pasteleria_id, categoria_id, nombre, descripcion, es_vegano, sin_gluten, personalizable, dias_anticipo)
                values (:pasteleria, :cat, :nombre, :desc, :vegano, :gluten, :personal, :anticipo) returning id""",
                datos(f).addValue("pasteleria", pasteleria), UUID.class);
        for (TamanoForm t : f.tamanos()) insertarTamano(id, t);
        guardarAlergenos(id, f.listaAlergenos());
        return id;
    }

    /**
     * Edita un producto propio. Los tamaños se comparan con los guardados:
     * los que traen id se actualizan, los nuevos se agregan y los que ya no vienen se borran
     * (si un tamaño ya tiene pedidos, no se puede borrar y se avisa).
     */
    @Transactional
    public void editar(UUID pasteleria, String uid, UUID id, ProductoForm f) {
        auditar(uid);
        revisarCategoriaYAlergenos(f);
        int n = db.update("""
                update catalogo.productos set categoria_id = :cat, nombre = :nombre, descripcion = :desc, es_vegano = :vegano,
                       sin_gluten = :gluten, personalizable = :personal, dias_anticipo = :anticipo,
                       embedding = null   -- así Miga vuelve a calcular su búsqueda por significado con los datos nuevos
                where id = :id and pasteleria_id = :pasteleria and eliminado_en is null""",
                datos(f).addValue("id", id).addValue("pasteleria", pasteleria));
        if (n == 0) throw noExiste();

        Set<UUID> guardados = new HashSet<>(db.queryForList(
                "select id from catalogo.tamanos_producto where producto_id = :id", new MapSqlParameterSource("id", id), UUID.class));
        Set<UUID> quedan = new HashSet<>();
        for (TamanoForm t : f.tamanos()) {
            if (t.id() != null && guardados.contains(t.id())) {
                db.update("update catalogo.tamanos_producto set nombre = :nombre, porciones = :porciones, precio = :precio where id = :tid",
                        new MapSqlParameterSource("nombre", t.nombre().strip()).addValue("porciones", t.porciones())
                                .addValue("precio", t.precio()).addValue("tid", t.id()));
                quedan.add(t.id());
            } else {
                insertarTamano(id, t);
            }
        }
        for (UUID quitar : guardados) {
            if (quedan.contains(quitar)) continue;
            try {
                db.update("delete from catalogo.tamanos_producto where id = :tid", new MapSqlParameterSource("tid", quitar));
            } catch (DataIntegrityViolationException e) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "Uno de los tamaños que quitaste ya tiene pedidos. Déjalo y cambia solo su precio.");
            }
        }
        db.update("delete from catalogo.producto_alergenos where producto_id = :id", new MapSqlParameterSource("id", id));
        guardarAlergenos(id, f.listaAlergenos());
    }

    /** Pausa o vuelve a mostrar un producto en la tienda. */
    @Transactional
    public void cambiarVisible(UUID pasteleria, String uid, UUID id, boolean visible) {
        auditar(uid);
        int n = db.update("update catalogo.productos set visible = :v where id = :id and pasteleria_id = :pasteleria and eliminado_en is null",
                new MapSqlParameterSource("v", visible).addValue("id", id).addValue("pasteleria", pasteleria));
        if (n == 0) throw noExiste();
    }

    /**
     * Elimina un producto. Es un borrado suave: deja de verse en todos lados, pero queda guardado
     * porque los pedidos y reseñas antiguos lo siguen nombrando.
     */
    @Transactional
    public void eliminar(UUID pasteleria, String uid, UUID id) {
        auditar(uid);
        int n = db.update("update catalogo.productos set eliminado_en = now(), visible = false where id = :id and pasteleria_id = :pasteleria and eliminado_en is null",
                new MapSqlParameterSource("id", id).addValue("pasteleria", pasteleria));
        if (n == 0) throw noExiste();
    }

    // ----- Ayudantes -----

    /** Le dice a la base quién hace el cambio, para que el trigger de auditoría lo anote. */
    private void auditar(String uid) {
        db.queryForObject("select set_config('emprendulce.usuario', :uid, true)", new MapSqlParameterSource("uid", uid), String.class);
    }

    /** Los datos comunes del producto como parámetros del SQL. */
    private static MapSqlParameterSource datos(ProductoForm f) {
        return new MapSqlParameterSource("cat", f.categoriaId()).addValue("nombre", f.nombre().strip())
                .addValue("desc", f.descripcionLimpia()).addValue("vegano", f.vegano()).addValue("gluten", f.gluten())
                .addValue("personal", f.personal()).addValue("anticipo", f.anticipo());
    }

    /** Revisa que la categoría y los alérgenos existan, y que no haya dos tamaños con el mismo nombre. */
    private void revisarCategoriaYAlergenos(ProductoForm f) {
        Integer cat = db.queryForObject("select count(*) from catalogo.categorias where id = :id", Map.of("id", f.categoriaId()), Integer.class);
        if (cat == null || cat == 0) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Esa categoría no existe.");
        if (!f.listaAlergenos().isEmpty()) {
            Integer n = db.queryForObject("select count(*) from catalogo.alergenos where id in (:ids)", Map.of("ids", f.listaAlergenos()), Integer.class);
            if (n == null || n != f.listaAlergenos().size()) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Uno de los alérgenos no existe.");
        }
        long distintos = f.tamanos().stream().map(t -> t.nombre().strip().toLowerCase()).distinct().count();
        if (distintos != f.tamanos().size()) throw new ErrorNegocio(HttpStatus.BAD_REQUEST, "Hay dos tamaños con el mismo nombre.");
    }

    /** Agrega un tamaño al producto. */
    private void insertarTamano(UUID producto, TamanoForm t) {
        db.update("insert into catalogo.tamanos_producto (producto_id, nombre, porciones, precio) values (:p, :nombre, :porciones, :precio)",
                new MapSqlParameterSource("p", producto).addValue("nombre", t.nombre().strip())
                        .addValue("porciones", t.porciones()).addValue("precio", t.precio()));
    }

    /** Guarda los alérgenos del producto. */
    private void guardarAlergenos(UUID producto, List<Integer> ids) {
        for (Integer a : ids) {
            db.update("insert into catalogo.producto_alergenos (producto_id, alergeno_id) values (:p, :a)",
                    new MapSqlParameterSource("p", producto).addValue("a", a));
        }
    }

    /** Mismo mensaje si no existe o si es de otra pastelería: no damos pistas de productos ajenos. */
    private static ErrorNegocio noExiste() {
        return new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese producto no existe.");
    }
}
