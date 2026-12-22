package cl.emprendulce.reportes.config;

import cl.emprendulce.reportes.comun.FiltroSesion;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final FiltroSesion filtro;

    public WebConfig(FiltroSesion filtro) {
        this.filtro = filtro;
    }

    /** FiltroSesion corre en todas las rutas de reportes: deja a la persona lista en la petición. */
    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(filtro).addPathPatterns("/reportes/**");
    }
}
