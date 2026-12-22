package cl.emprendulce.catalogo.config;

import cl.emprendulce.catalogo.panel.FiltroPanel;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final FiltroPanel filtro;

    public WebConfig(FiltroPanel filtro) {
        this.filtro = filtro;
    }

    /** El filtro del panel corre antes de cada ruta /catalogo/panel/**. */
    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(filtro).addPathPatterns("/catalogo/panel/**");
    }
}
