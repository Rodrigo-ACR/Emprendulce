package cl.emprendulce.postulaciones.postulaciones;

import java.text.Normalizer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Convierte la dirección de una pastelería en coordenadas (para el mapa y la búsqueda por cercanía).
 *
 * 1. Pregunta a Nominatim, el buscador gratis de OpenStreetMap (pide un nombre de app y máximo 1 consulta por segundo;
 *    aquí solo se usa al aprobar una postulación, así que son muy pocas).
 * 2. Si Nominatim no responde o no la encuentra, usa el centro aproximado de la comuna.
 * 3. Si tampoco conoce la comuna, usa la Plaza de Armas de Santiago (la pastelería puede corregirlo después).
 */
@Service
public class Geocodificador {

    private static final Logger log = LoggerFactory.getLogger(Geocodificador.class);
    public record Punto(double lat, double lng, String origen) {}

    /** Centro aproximado de las comunas de Santiago (lat, lng). Se busca sin tildes y en minúsculas. */
    private static final Map<String, double[]> COMUNAS = Map.ofEntries(
            Map.entry("santiago", new double[] {-33.4378, -70.6505}), Map.entry("providencia", new double[] {-33.4314, -70.6093}),
            Map.entry("las condes", new double[] {-33.4089, -70.5674}), Map.entry("nunoa", new double[] {-33.4569, -70.5975}),
            Map.entry("la florida", new double[] {-33.5227, -70.5980}), Map.entry("puente alto", new double[] {-33.6117, -70.5758}),
            Map.entry("maipu", new double[] {-33.5108, -70.7573}), Map.entry("san bernardo", new double[] {-33.5922, -70.6996}),
            Map.entry("la reina", new double[] {-33.4453, -70.5395}), Map.entry("vitacura", new double[] {-33.3806, -70.5703}),
            Map.entry("lo barnechea", new double[] {-33.3500, -70.5167}), Map.entry("penalolen", new double[] {-33.4830, -70.5500}),
            Map.entry("macul", new double[] {-33.4920, -70.5990}), Map.entry("san miguel", new double[] {-33.4973, -70.6510}),
            Map.entry("la cisterna", new double[] {-33.5300, -70.6640}), Map.entry("el bosque", new double[] {-33.5620, -70.6760}),
            Map.entry("la granja", new double[] {-33.5390, -70.6250}), Map.entry("la pintana", new double[] {-33.5830, -70.6340}),
            Map.entry("san joaquin", new double[] {-33.4960, -70.6280}), Map.entry("pedro aguirre cerda", new double[] {-33.4900, -70.6780}),
            Map.entry("lo espejo", new double[] {-33.5210, -70.6900}), Map.entry("estacion central", new double[] {-33.4590, -70.6990}),
            Map.entry("cerrillos", new double[] {-33.4970, -70.7160}), Map.entry("quinta normal", new double[] {-33.4280, -70.6970}),
            Map.entry("lo prado", new double[] {-33.4440, -70.7250}), Map.entry("pudahuel", new double[] {-33.4400, -70.7600}),
            Map.entry("cerro navia", new double[] {-33.4250, -70.7350}), Map.entry("renca", new double[] {-33.4060, -70.7280}),
            Map.entry("quilicura", new double[] {-33.3600, -70.7300}), Map.entry("huechuraba", new double[] {-33.3670, -70.6340}),
            Map.entry("conchali", new double[] {-33.3800, -70.6750}), Map.entry("independencia", new double[] {-33.4160, -70.6640}),
            Map.entry("recoleta", new double[] {-33.4060, -70.6400}), Map.entry("san ramon", new double[] {-33.5360, -70.6420}),
            Map.entry("colina", new double[] {-33.2000, -70.6700}), Map.entry("lampa", new double[] {-33.2850, -70.8750}),
            Map.entry("pirque", new double[] {-33.6340, -70.5500}), Map.entry("san jose de maipo", new double[] {-33.6420, -70.3520}),
            Map.entry("buin", new double[] {-33.7320, -70.7420}), Map.entry("talagante", new double[] {-33.6640, -70.9290}),
            Map.entry("padre hurtado", new double[] {-33.5750, -70.8150}), Map.entry("penaflor", new double[] {-33.6060, -70.8760}));
    private static final double[] PLAZA_DE_ARMAS = {-33.4378, -70.6505};

    private final boolean activo;
    private final RestClient http;

    public Geocodificador(@Value("${emprendulce.geocodificar:true}") boolean activo,
                          @Value("${emprendulce.nominatim:https://nominatim.openstreetmap.org}") String url) {
        this.activo = activo;
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(Duration.ofSeconds(4));
        f.setReadTimeout(Duration.ofSeconds(6));
        // Nominatim pide que cada app se identifique
        this.http = RestClient.builder().baseUrl(url).requestFactory(f)
                .defaultHeader("User-Agent", "Emprendulce/1.0 (proyecto de titulo, Duoc UC)").build();
    }

    /** Devuelve las coordenadas de la dirección, siempre (con el mejor dato disponible). */
    @SuppressWarnings("unchecked")
    public Punto ubicar(String direccion, String comuna) {
        if (activo) {
            try {
                List<Map<String, Object>> r = http.get()
                        .uri(u -> u.path("/search").queryParam("q", direccion + ", " + comuna + ", Chile")
                                .queryParam("format", "json").queryParam("limit", 1).queryParam("countrycodes", "cl").build())
                        .retrieve().body(List.class);
                if (r != null && !r.isEmpty()) {
                    return new Punto(Double.parseDouble(r.get(0).get("lat").toString()), Double.parseDouble(r.get(0).get("lon").toString()), "direccion");
                }
            } catch (Exception e) {
                log.warn("Nominatim no respondió ({}); se usa el centro de la comuna", e.getMessage());
            }
        }
        double[] c = COMUNAS.get(normalizar(comuna));
        return c != null ? new Punto(c[0], c[1], "comuna") : new Punto(PLAZA_DE_ARMAS[0], PLAZA_DE_ARMAS[1], "santiago");
    }

    /** "Ñuñoa" -> "nunoa" */
    static String normalizar(String s) {
        return Normalizer.normalize(s == null ? "" : s.toLowerCase().strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }
}
