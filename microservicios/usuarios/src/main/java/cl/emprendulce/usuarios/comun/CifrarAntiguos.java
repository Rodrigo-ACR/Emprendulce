package cl.emprendulce.usuarios.comun;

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
 * Al partir, cifra los datos que todavía estén sin cifrar (los de antes del archivo 27 o los de prueba).
 * - usuarios: RUT (y su huella) y teléfono.
 * - direcciones: calle, número, depto y referencia.
 * Va de a 200 filas y solo toca lo que no empieza con "v1:", así que se puede correr siempre.
 * Si la base todavía no tiene el archivo 27, avisa en el log y no hace nada.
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
            int u = usuarios();
            int d = direcciones();
            if (u + d > 0) log.info("Datos antiguos cifrados: {} cuentas y {} direcciones.", u, d);
        } catch (org.springframework.dao.DataAccessException e) {
            log.warn("No se pudieron cifrar los datos antiguos (¿falta el archivo 27?): {}", e.getMessage());
        }
    }

    /** 1. Cuentas con RUT o teléfono sin cifrar. */
    int usuarios() {
        int total = 0;
        while (true) {
            List<Map<String, Object>> filas = db.queryForList("""
                    select id, rut, telefono from emprendulce.usuarios
                    where (rut <> '' and rut not like 'v1:%') or (telefono <> '' and telefono not like 'v1:%') limit 200""", Map.of());
            if (filas.isEmpty()) return total;
            for (Map<String, Object> f : filas) {
                String rut = (String) f.get("rut");
                String tel = (String) f.get("telefono");
                boolean rutPlano = rut != null && !rut.isEmpty() && !Cifrado.esCifrado(rut);
                db.update("""
                        update emprendulce.usuarios set rut = :rut, rut_huella = coalesce(:huella, rut_huella), telefono = :tel where id = :id""",
                        new MapSqlParameterSource("id", f.get("id"))
                                .addValue("rut", rutPlano ? cifrado.cifrar(rut) : rut)
                                .addValue("huella", rutPlano ? cifrado.huella(rut) : null)
                                .addValue("tel", plano(tel)));
            }
            total += filas.size();
        }
    }

    /** 2. Direcciones con algún campo sin cifrar. */
    int direcciones() {
        int total = 0;
        while (true) {
            List<Map<String, Object>> filas = db.queryForList("""
                    select id, calle, numero, depto, referencia from emprendulce.direcciones
                    where (calle <> '' and calle not like 'v1:%') or (numero <> '' and numero not like 'v1:%')
                       or (depto <> '' and depto not like 'v1:%') or (referencia <> '' and referencia not like 'v1:%') limit 200""", Map.of());
            if (filas.isEmpty()) return total;
            for (Map<String, Object> f : filas) {
                db.update("update emprendulce.direcciones set calle = :c, numero = :n, depto = :d, referencia = :r where id = :id",
                        new MapSqlParameterSource("id", f.get("id")).addValue("c", plano((String) f.get("calle")))
                                .addValue("n", plano((String) f.get("numero"))).addValue("d", plano((String) f.get("depto")))
                                .addValue("r", plano((String) f.get("referencia"))));
            }
            total += filas.size();
        }
    }

    /** Cifra solo si está sin cifrar. */
    private String plano(String v) {
        if (v == null || v.isEmpty() || Cifrado.esCifrado(v)) return v;   // vacío o ya cifrado: queda igual
        return cifrado.cifrar(v);
    }
}
