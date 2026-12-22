package cl.emprendulce.usuarios.config;

import cl.emprendulce.usuarios.web.FiltroDosPasos;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final FiltroDosPasos filtro;

    /** Recibe el filtro que revisa los dos pasos. */
    public WebConfig(FiltroDosPasos filtro) {
        this.filtro = filtro;
    }

    /** Todo exige haber pasado los dos pasos, menos las rutas para ingresar y saber quién soy. */
    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(filtro)
            .addPathPatterns("/usuarios/**")
            .excludePathPatterns(
                "/usuarios/yo",
                "/usuarios/registro",
                "/usuarios/sesion",
                "/usuarios/dos-pasos/verificar",
                "/usuarios/dos-pasos/reenviar",
                "/usuarios/salir");   // salir siempre se puede, aunque no haya terminado los dos pasos
    }
}
