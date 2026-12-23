package cl.emprendulce.catalogo.cuenta;

import cl.emprendulce.catalogo.publico.CatalogoRepositorio;
import cl.emprendulce.catalogo.publico.Vistas.TarjetaProducto;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Favoritos de la persona (el corazón de cada producto). FiltroCuenta ya dejó su id en la petición. */
@RestController
@RequestMapping("/catalogo/favoritos")
public class FavoritosControlador {

    private final CatalogoRepositorio catalogo;

    public FavoritosControlador(CatalogoRepositorio catalogo) {
        this.catalogo = catalogo;
    }

    /** Mis favoritos como tarjetas (los más nuevos primero; sin los ocultos o borrados). */
    @GetMapping
    public List<TarjetaProducto> listar(@RequestAttribute(FiltroCuenta.USUARIO) UUID usuario) {
        return catalogo.favoritos(usuario);
    }

    /** Solo los ids, para pintar los corazones en cualquier página. */
    @GetMapping("/ids")
    public List<String> ids(@RequestAttribute(FiltroCuenta.USUARIO) UUID usuario) {
        return catalogo.idsFavoritos(usuario);
    }

    /** Marca un producto como favorito (si ya estaba, no pasa nada). */
    @PutMapping("/{producto}")
    public Map<String, Object> agregar(@RequestAttribute(FiltroCuenta.USUARIO) UUID usuario, @PathVariable UUID producto) {
        catalogo.agregarFavorito(usuario, producto);
        return Map.of("favorito", true);
    }

    /** Lo quita de favoritos. */
    @DeleteMapping("/{producto}")
    @ResponseStatus(HttpStatus.OK)
    public Map<String, Object> quitar(@RequestAttribute(FiltroCuenta.USUARIO) UUID usuario, @PathVariable UUID producto) {
        catalogo.quitarFavorito(usuario, producto);
        return Map.of("favorito", false);
    }
}
