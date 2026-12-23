package cl.emprendulce.archivos.sitio;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ajustes del sitio guardados en la base (tabla sitio_ajustes, archivo 28), en vez de archivos en el disco:
 * - "banners": la lista de banners de la portada.
 * - "portada.actual": el nombre de la imagen principal.
 * - "portada.ajuste": cómo se acomoda esa imagen (x, y, zoom).
 *
 * La primera vez que se pide algo que no está en la base, se busca el archivo antiguo del disco
 * (banners.json, actual, ajuste.json) y se copia a la base. Así no se pierde lo que ya estaba configurado.
 * "Quitar" guarda un null (y no borra la fila): así no se vuelve a copiar el archivo antiguo.
 */
@Component
public class AjustesSitio {

    private static final Logger log = LoggerFactory.getLogger(AjustesSitio.class);
    /** Dónde estaba cada ajuste en el disco (relativo a la carpeta de archivos). */
    private static final Map<String, String> ARCHIVO_ANTIGUO = Map.of(
            "banners", "sitio/banners/banners.json",
            "portada.actual", "sitio/portada/actual",
            "portada.ajuste", "sitio/portada/ajuste.json");

    private final NamedParameterJdbcTemplate db;
    private final JsonMapper json;
    private final Path carpeta;

    public AjustesSitio(NamedParameterJdbcTemplate db, JsonMapper json, @Value("${emprendulce.carpeta}") String carpeta) {
        this.db = db;
        this.json = json;
        this.carpeta = Paths.get(carpeta).toAbsolutePath().normalize();
    }

    /**
     * Lee un ajuste como JSON (bytes) o null si no hay.
     * 1. Busca en la base.
     * 2. Si no está, copia el archivo antiguo del disco (si existe) y lo devuelve.
     */
    public byte[] leer(String clave) {
        List<String> filas = db.queryForList("select valor::text from emprendulce.sitio_ajustes where clave = :c", Map.of("c", clave), String.class);
        if (!filas.isEmpty()) {
            String v = filas.get(0);
            return "null".equals(v) ? null : v.getBytes(StandardCharsets.UTF_8);
        }
        return copiarDelDisco(clave);
    }

    /** Guarda un ajuste (JSON). quien: el admin que lo cambió (para la auditoría), puede ser null. */
    public void guardar(String clave, byte[] valor, java.util.UUID quien) {
        db.update("""
                insert into emprendulce.sitio_ajustes (clave, valor, actualizado_en, actualizado_por)
                values (:c, cast(:v as jsonb), now(), :q)
                on conflict (clave) do update set valor = excluded.valor, actualizado_en = now(), actualizado_por = excluded.actualizado_por""",
                new MapSqlParameterSource("c", clave).addValue("v", valor == null ? "null" : new String(valor, StandardCharsets.UTF_8)).addValue("q", quien));
    }

    /** Quita un ajuste (guarda null). */
    public void quitar(String clave, java.util.UUID quien) {
        guardar(clave, null, quien);
    }

    /** Lee un texto simple guardado como JSON (por ejemplo el nombre de la imagen actual). */
    public String leerTexto(String clave) {
        byte[] b = leer(clave);
        if (b == null) return null;
        try {
            return json.readValue(b, String.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Guarda un texto simple como JSON. */
    public void guardarTexto(String clave, String texto, java.util.UUID quien) {
        guardar(clave, texto == null ? null : json.writeValueAsBytes(texto), quien);
    }

    /** Copia a la base el archivo antiguo del disco, si existe (solo la primera vez). */
    private byte[] copiarDelDisco(String clave) {
        String ruta = ARCHIVO_ANTIGUO.get(clave);
        if (ruta == null) return null;
        Path archivo = carpeta.resolve(ruta).normalize();
        if (!archivo.startsWith(carpeta) || !Files.isRegularFile(archivo)) return null;
        try {
            byte[] b = Files.readAllBytes(archivo);
            // "actual" era texto simple (el nombre): se guarda como texto JSON
            if (clave.equals("portada.actual")) b = json.writeValueAsBytes(new String(b, StandardCharsets.UTF_8).trim());
            json.readTree(b);   // que sea JSON válido antes de guardarlo
            guardar(clave, b, null);
            log.info("Ajuste {} copiado del disco a la base.", clave);
            return b;
        } catch (IOException | RuntimeException e) {
            log.warn("No se pudo copiar {} del disco: {}", ruta, e.getMessage());
            return null;
        }
    }
}
