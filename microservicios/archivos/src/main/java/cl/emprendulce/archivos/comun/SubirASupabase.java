package cl.emprendulce.archivos.comun;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Copia de una sola vez las fotos y documentos que ya están en el disco a Supabase.
 * Solo corre si SUBIR_A_SUPABASE=si; al terminar, el servicio se apaga solo.
 * Se usa así (ver LEEME):  docker compose run --rm -e SUBIR_A_SUPABASE=si archivos
 */
@Component
public class SubirASupabase implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SubirASupabase.class);

    private final Almacen almacen;
    private final ConfigurableApplicationContext contexto;
    private final boolean activo;

    public SubirASupabase(Almacen almacen, ConfigurableApplicationContext contexto,
                          @Value("${emprendulce.subir-a-supabase:no}") String subir) {
        this.almacen = almacen;
        this.contexto = contexto;
        this.activo = "si".equalsIgnoreCase(subir.trim());
    }

    /**
     * 1. Si no se pidió, no hace nada (el servicio parte normal).
     * 2. Si se pidió, copia todo, muestra cuántos y apaga el servicio (código 0 si salió bien, 1 si hubo errores).
     */
    @Override
    public void run(ApplicationArguments args) {
        if (!activo) return;
        int codigo;
        try {
            int[] c = almacen.copiarDiscoANube();
            log.info("Copia a Supabase lista: {} copiados, {} ya estaban, {} con error", c[0], c[1], c[2]);
            codigo = c[2] == 0 ? 0 : 1;
        } catch (RuntimeException e) {
            log.error("No se pudo copiar a Supabase: {}", e.getMessage());
            codigo = 1;
        }
        int fin = codigo;
        System.exit(SpringApplication.exit(contexto, () -> fin));
    }
}
