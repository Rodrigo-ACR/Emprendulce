package cl.emprendulce.catalogo.publico;

/**
 * Filtros del buscador. Todo es opcional.
 * orden: relevancia | estrellas | precio_asc | precio_desc | cercania
 */
public record Filtros(String q, String categoria, Boolean vegano, Boolean sinGluten, Integer precioMax,
                      Double lat, Double lng, Double km, String orden, int pagina, int tamano) {

    /** Deja los valores dentro de rangos seguros (nadie puede pedir 10.000 productos de una vez). */
    public Filtros {
        q = (q == null || q.isBlank()) ? null : q.strip();
        if (q != null && q.length() > 80) q = q.substring(0, 80);
        if (pagina < 0) pagina = 0;
        if (tamano < 1 || tamano > 24) tamano = 12;
        if (km != null && (km <= 0 || km > 50)) km = 50.0;
        if (lat != null && (lat < -90 || lat > 90)) lat = null;
        if (lng != null && (lng < -180 || lng > 180)) lng = null;
        if (lat == null || lng == null) { lat = null; lng = null; }
    }
}
