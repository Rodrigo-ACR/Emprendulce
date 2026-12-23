package cl.emprendulce.postulaciones.comun;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Al partir, cifra lo que todavía esté sin cifrar (de antes del archivo 27 o de los datos de prueba):
 * - postulaciones: RUT (con su huella) y teléfono.
 * - pastelerias: RUT (con su huella).
 * Va de a 200 filas y solo toca lo que no empieza con "v1:", así que se puede correr siempre.
 */
@Component
public class CifrarAntiguos implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CifrarAntiguos.class);
    private final NamedParameterJdbcTemplate db;
    private final Cifrado cifrado;

    public CifrarAntiguos(NamedParameterJdbcTemplate db, Cifrado cifrado) {
        this.db = db;
        this.cifrado = cifrado;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int po = postulaciones();
            int pa = pastelerias();
            if (po + pa > 0) log.info("Datos antiguos cifrados: {} postulaciones y {} pastelerías.", po, pa);
        } catch (org.springframework.dao.DataAccessException e) {
            log.warn("No se pudieron cifrar los datos antiguos (¿falta el archivo 27?): {}", e.getMessage());
        }
    }

    /** 1. Postulaciones con RUT o teléfono sin cifrar. */
    int postulaciones() {
        int total = 0;
        while (true) {
            List<Map<String, Object>> filas = db.queryForList("""
                    select id, rut, telefono from emprendulce.postulaciones
                    where (rut <> '' and rut not like 'v1:%') or (telefono <> '' and telefono not like 'v1:%') limit 200""", Map.of());
            if (filas.isEmpty()) return total;
            for (Map<String, Object> f : filas) {
                String rut = (String) f.get("rut");
                boolean plano = rut != null && !rut.isEmpty() && !Cifrado.esCifrado(rut);
                db.update("update emprendulce.postulaciones set rut = :rut, rut_huella = coalesce(:h, rut_huella), telefono = :tel where id = :id",
                        new MapSqlParameterSource("id", f.get("id")).addValue("rut", plano ? cifrado.cifrar(rut) : rut)
                                .addValue("h", plano ? cifrado.huella(rut) : null).addValue("tel", cifrarSiFalta((String) f.get("telefono"))));
            }
            total += filas.size();
        }
    }

    /** 2. Pastelerías con el RUT sin cifrar. */
    int pastelerias() {
        int total = 0;
        while (true) {
            List<Map<String, Object>> filas = db.queryForList("""
                    select id, rut from emprendulce.pastelerias where rut <> '' and rut not like 'v1:%' limit 200""", Map.of());
            if (filas.isEmpty()) return total;
            for (Map<String, Object> f : filas) {
                String rut = (String) f.get("rut");
                db.update("update emprendulce.pastelerias set rut = :rut, rut_huella = :h where id = :id",
                        new MapSqlParameterSource("id", f.get("id")).addValue("rut", cifrado.cifrar(rut)).addValue("h", cifrado.huella(rut)));
            }
            total += filas.size();
        }
    }

    /** Cifra solo si está sin cifrar (vacío o null quedan igual). */
    private String cifrarSiFalta(String v) {
        if (v == null || v.isEmpty() || Cifrado.esCifrado(v)) return v;
        return cifrado.cifrar(v);
    }
}
