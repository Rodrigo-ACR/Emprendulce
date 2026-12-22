package cl.emprendulce.pedidos.config;

import cl.emprendulce.pedidos.comun.FiltroSesion;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final FiltroSesion filtro;

    public WebConfig(FiltroSesion filtro) {
        this.filtro = filtro;
    }

    /** FiltroSesion corre en todo pedidos y pagos, menos en el retorno de Webpay. */
    @Override
    public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(filtro).addPathPatterns("/pedidos/**", "/pagos/**").excludePathPatterns("/pagos/webpay/retorno");
    }
}
