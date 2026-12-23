package cl.emprendulce.catalogo.config;

import cl.emprendulce.catalogo.panel.FiltroPanel;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final FiltroPanel filtro;
    private final cl.emprendulce.catalogo.cuenta.FiltroCuenta cuenta;

    public WebConfig(FiltroPanel filtro, cl.emprendulce.catalogo.cuenta.FiltroCuenta cuenta) {
        this.filtro = filtro;
        this.cuenta = cuenta;
    }

    /** El filtro del panel corre antes de cada ruta /catalogo/panel/**. */
    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(filtro).addPathPatterns("/catalogo/panel/**");
        registro.addInterceptor(cuenta).addPathPatterns("/catalogo/favoritos", "/catalogo/favoritos/**");   // la cuenta de cualquier persona
    }
}
