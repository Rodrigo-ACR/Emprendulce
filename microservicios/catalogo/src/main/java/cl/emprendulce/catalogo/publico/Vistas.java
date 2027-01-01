package cl.emprendulce.catalogo.publico;

import java.util.List;

/** Lo que devuelve el catálogo público. Nunca se devuelven datos privados (RUT, teléfono, usuario). */
public final class Vistas {
    private Vistas() {}

    public record Categoria(int id, String nombre, String slug, String icono) {}

    public record Alergeno(int id, String nombre) {}

    public record PasteleriaResumen(String nombre, String slug, boolean verificada, double promedio, int totalResenas,
                                    String colorEstrellas, String nivel) {}

    // slug = nombre corto para la dirección: /p/<slug de la pastelería>/<slug del producto>
    public record TarjetaProducto(String id, String nombre, String slug, String foto, String categoria, String icono,
                                  boolean vegano, boolean sinGluten, int precioDesde, Double distanciaKm,
                                  PasteleriaResumen pasteleria) {}

    public record Pagina(List<TarjetaProducto> productos, boolean hayMas) {}

    public record Tamano(String id, String nombre, Integer porciones, int precio) {}

    public record DetalleProducto(String id, String nombre, String slug, String descripcion, String foto, Categoria categoria,
                                  boolean vegano, boolean sinGluten, boolean personalizable, int diasAnticipo,
                                  List<Tamano> tamanos, List<Alergeno> alergenos, PasteleriaResumen pasteleria,
                                  ResenasProducto resenas,
                                  List<String> fotos,       // todas sus fotos para la galería: la principal primero (máximo 5)
                                  Disponibilidad disponibilidad) {}   // si la pastelería está pausada o tiene días cerrados

    /** Un período en que la pastelería no atiende (fechas AAAA-MM-DD, ambas incluidas). */
    public record DiaCerrado(String desde, String hasta, String motivo) {}

    /**
     * Si la pastelería recibe pedidos.
     * - pausada: la dueña la pausó (no se puede pedir nada) y su mensaje.
     * - cerrados: los períodos cerrados de hoy en adelante (máximo los próximos 5).
     */
    public record Disponibilidad(boolean pausada, String mensajePausa, List<DiaCerrado> cerrados) {}   // todas sus fotos para la galería: la principal primero (máximo 5)

    /** Reseñas de un producto: su promedio, cuántas tiene y las últimas (las demás quedan en el perfil de la pastelería). */
    public record ResenasProducto(double promedio, int total, String colorEstrellas, List<Resena> ultimas) {}

    public record Horario(int dia, String abre, String cierra) {}

    // avatar: el ícono que eligió quien escribió la reseña (un nombre de assets/svg/svg-avatares)
    // colores: los colores que le cambió a su avatar ({ "#ORIGINAL": "#NUEVO" }, solo #RRGGBB)
    // respuesta: lo que contestó la pastelería (null si no ha respondido)
    public record Resena(String id, int estrellas, String texto, String autora, String fecha, String avatar,
                         java.util.Map<String, String> colores, String respuesta) {}

    public record PerfilPasteleria(String nombre, String slug, String historia, String fotoChef, String fotoLocal,
                                   String tema, String direccion, String comuna, boolean verificada, double promedio,
                                   int totalResenas, String colorEstrellas, String nivel, int costoDespacho,
                                   Double lat, Double lng,                    // punto del local, para el mapa
                                   List<Horario> horarios, List<TarjetaProducto> productos, List<Resena> resenas,
                                   String avatarChef, java.util.Map<String, String> coloresChef,
                                   String instagram, String whatsapp,     // contacto público (opcional)
                                   Disponibilidad disponibilidad) {}   // el avatar de la dueña: se muestra si no subió foto de la chef

    // foto = la del local (o la de la chef si no hay), para el carrusel; lat y lng para el mapa de cercanas
    public record TarjetaPasteleria(String nombre, String slug, String comuna, boolean verificada, double promedio,
                                    int totalResenas, String colorEstrellas, String nivel, Double distanciaKm,
                                    int productos, String foto, Double lat, Double lng) {}

    /**
     * Vitrina de la portada: una pastelería con algunos de sus productos.
     * delMomento = true en la que tiene más reseñas buenas (4 o 5 estrellas) en los últimos 30 días.
     * totalProductos = cuántos tiene en total (en la tarjeta se muestran hasta 3).
     */
    public record Vitrina(String nombre, String slug, String foto, String direccion, String comuna, boolean verificada,
                          double promedio, int totalResenas, String colorEstrellas, String nivel, Double distanciaKm,
                          boolean delMomento, int totalProductos, List<TarjetaProducto> productos) {}

    /** Pack sorpresa: retiroHasta en hora de Chile; direccion y comuna, dónde se retira. */
    public record Pack(String id, String titulo, String descripcion, int precioOriginal, int precio, int disponibles,
                       String retiroHasta, double distanciaKm, String pasteleria, String slug, String nivel,
                       String direccion, String comuna) {}
}
