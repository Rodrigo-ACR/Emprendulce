package cl.emprendulce.archivos.config;

import cl.emprendulce.archivos.comun.FiltroSesion;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final FiltroSesion filtro;

    public WebConfig(FiltroSesion filtro) {
        this.filtro = filtro;
    }

    /** FiltroSesion corre en las rutas con sesión (panel, postulación y admin), no al ver fotos públicas. */
    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(filtro).addPathPatterns("/archivos/panel/**", "/archivos/postulacion/**", "/archivos/admin/**");
    }
}
