package cl.emprendulce.pedidos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cl.emprendulce.pedidos.pagos.Webpay;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/** Revisa que el servicio no arranque con pagos de prueba en producción ("Antes de publicar" de la auditoría). */
class WebpayModoTest {

    static final String CODIGO_PRUEBA = "597055555532";
    static final String LLAVE_PRUEBA = "579B532A7440BB0C9079DED94D31EA1615BACEB56610332264630D42D0A36B1C";

    Webpay crear(String modo, String codigo, String llave, String entorno) {
        return new Webpay(RestClient.builder(), modo, codigo, llave, "https://localhost", entorno);
    }

    @Test
    void enDesarrolloElSimuladoArranca() {
        assertThat(crear("simulado", CODIGO_PRUEBA, LLAVE_PRUEBA, "desarrollo").simulado()).isTrue();
    }

    @Test
    void enProduccionNoArrancaConPagosDePrueba() {
        assertThatThrownBy(() -> crear("simulado", CODIGO_PRUEBA, LLAVE_PRUEBA, "produccion"))
            .isInstanceOf(IllegalStateException.class).hasMessageContaining("WEBPAY_MODO=produccion");
        assertThatThrownBy(() -> crear("integracion", CODIGO_PRUEBA, LLAVE_PRUEBA, "produccion"))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void produccionExigeCredencialesPropias() {
        assertThatThrownBy(() -> crear("produccion", CODIGO_PRUEBA, LLAVE_PRUEBA, "produccion"))
            .hasMessageContaining("WEBPAY_CODIGO y WEBPAY_LLAVE propios");
        assertThatThrownBy(() -> crear("produccion", "597012345678", LLAVE_PRUEBA, "produccion"))
            .hasMessageContaining("propios");
        assertThat(crear("produccion", "597012345678", "LLAVEPROPIA123", "produccion").simulado()).isFalse();
    }

    @Test
    void modoDesconocidoNoArranca() {
        assertThatThrownBy(() -> crear("gratis", CODIGO_PRUEBA, LLAVE_PRUEBA, "desarrollo")).hasMessageContaining("simulado, integracion o produccion");
    }
}
