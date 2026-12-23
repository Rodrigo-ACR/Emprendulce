package cl.emprendulce.catalogo.publico;

import cl.emprendulce.catalogo.comun.ErrorNegocio;
import cl.emprendulce.catalogo.publico.Vistas.*;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Rutas públicas: cualquiera puede mirar el catálogo sin cuenta. */
@RestController
public class CatalogoControlador {

    private final CatalogoRepositorio repo;
    private final double latDefecto;
    private final double lngDefecto;

    public CatalogoControlador(CatalogoRepositorio repo,
                               @Value("${emprendulce.ubicacion-defecto.lat}") double latDefecto,
                               @Value("${emprendulce.ubicacion-defecto.lng}") double lngDefecto) {
        this.repo = repo;
        this.latDefecto = latDefecto;
        this.lngDefecto = lngDefecto;
    }

    /** Categorías. Cambian casi nunca: el navegador las guarda 1 hora. */
    @GetMapping("/catalogo/categorias")
    public ResponseEntity<List<Categoria>> categorias() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(java.time.Duration.ofHours(1)).cachePublic()).body(repo.categorias());
    }

    /** Alérgenos (para el filtro y el formulario de productos). */
    @GetMapping("/catalogo/alergenos")
    public List<Alergeno> alergenos() {
        return repo.alergenos();
    }

    /** Buscador con filtros. Ejemplo: /catalogo/productos?q=torta&vegano=true&orden=precio_asc */
    @GetMapping("/catalogo/productos")
    public Pagina buscar(@RequestParam(required = false) String q,
                         @RequestParam(required = false) String categoria,
                         @RequestParam(required = false) Boolean vegano,
                         @RequestParam(required = false) Boolean sinGluten,
                         @RequestParam(required = false) Integer precioMax,
                         @RequestParam(required = false) Double lat,
                         @RequestParam(required = false) Double lng,
                         @RequestParam(required = false) Double km,
                         @RequestParam(required = false) String orden,
                         @RequestParam(defaultValue = "0") int pagina,
                         @RequestParam(defaultValue = "12") int tamano) {
        return repo.buscar(new Filtros(q, categoria, vegano, sinGluten, precioMax, lat, lng, km, orden, pagina, tamano));
    }

    /** Detalle de un producto. Si no existe o está oculto: 404. */
    @GetMapping("/catalogo/productos/{id}")
    public DetalleProducto detalle(@PathVariable UUID id) {
        return repo.detalle(id).orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese producto no existe o ya no está disponible."));
    }

    /** Otros productos de la misma pastelería, para el carrusel de la página del producto. */
    @GetMapping("/catalogo/productos/{id}/de-la-pasteleria")
    public List<TarjetaProducto> deLaPasteleria(@PathVariable UUID id) {
        return repo.deLaMismaPasteleria(id);
    }

    /** Productos parecidos (misma categoría, otras pastelerías), por páginas para el botón "Ver más". */
    @GetMapping("/catalogo/productos/{id}/similares")
    public Pagina similares(@PathVariable UUID id, @RequestParam(defaultValue = "0") int pagina,
                            @RequestParam(defaultValue = "4") int tamano) {
        return repo.similares(id, pagina, tamano);
    }

    /**
     * Detalle de un producto por su dirección legible, sin id: /pastelerias/dona-rosa/productos/galletas-de-avena.
     * Los nombres cortos solo pueden traer minúsculas, números y guiones.
     */
    @GetMapping("/pastelerias/{pasteleria}/productos/{producto}")
    public DetalleProducto detallePorSlugs(@PathVariable String pasteleria, @PathVariable String producto) {
        if (!pasteleria.matches("[a-z0-9-]{1,90}") || !producto.matches("[a-z0-9-]{1,90}")) {
            throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese producto no existe o ya no está disponible.");
        }
        return repo.detallePorSlugs(pasteleria, producto)
                .orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "Ese producto no existe o ya no está disponible."));
    }

    /** Packs sorpresa cerca. Sin ubicación, usa la plaza de Puente Alto. */
    @GetMapping("/catalogo/packs")
    public List<Pack> packs(@RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng,
                            @RequestParam(defaultValue = "5") double km) {
        boolean valido = lat != null && lng != null && Math.abs(lat) <= 90 && Math.abs(lng) <= 180;
        return repo.packs(valido ? lat : latDefecto, valido ? lng : lngDefecto, km <= 0 ? 5 : km);
    }

    /** Lista de pastelerías (con distancia si viene un punto). */
    @GetMapping("/pastelerias")
    public List<TarjetaPasteleria> pastelerias(@RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng,
                                               @RequestParam(required = false) Double km) {
        return repo.pastelerias(lat, lng, km);
    }

    /**
     * Vitrinas de la portada: cada pastelería con hasta 3 productos, la "del momento" primero.
     * Con lat y lng muestra solo las cercanas (máximo 50 km) ordenadas por distancia.
     */
    @GetMapping("/catalogo/vitrinas")
    public List<Vitrina> vitrinas(@RequestParam(required = false) Double lat, @RequestParam(required = false) Double lng,
                                  @RequestParam(required = false) Double km) {
        return repo.vitrinas(lat, lng, km);
    }

    /** Perfil público de una pastelería por su dirección corta (emprendulce.cl/p/dona-rosa). */
    @GetMapping("/pastelerias/{slug}")
    public PerfilPasteleria perfil(@PathVariable String slug) {
        if (!slug.matches("[a-z0-9-]{1,90}")) throw new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa pastelería no existe.");
        return repo.perfil(slug).orElseThrow(() -> new ErrorNegocio(HttpStatus.NOT_FOUND, "Esa pastelería no existe."));
    }
}
