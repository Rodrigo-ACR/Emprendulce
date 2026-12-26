package cl.emprendulce.produccion.config;

import cl.emprendulce.produccion.comun.FiltroSesion;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final FiltroSesion filtro;

    public WebConfig(FiltroSesion filtro) {
        this.filtro = filtro;
    }

    /** FiltroSesion corre en todas las rutas de producción y merma: deja a la persona lista en la petición. */
    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(filtro).addPathPatterns("/produccion/**", "/merma/**", "/ganancias/**", "/inventario/**");
    }
}
