package cl.emprendulce.notificaciones.push;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import cl.emprendulce.notificaciones.comun.FiltroSesion;
import cl.emprendulce.notificaciones.comun.ManejoErrores;
import cl.emprendulce.notificaciones.config.SeguridadConfig;
import cl.emprendulce.notificaciones.config.WebConfig;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Las rutas de avisos: piden sesión verificada, validan el token y cada persona toca solo lo suyo. */
@WebMvcTest(AvisosControlador.class)
@Import({SeguridadConfig.class, WebConfig.class, FiltroSesion.class, ManejoErrores.class})
class AvisosControladorTest {

    static final String ROSA = "00000000-0000-0000-0000-000000000002";
    static final String TOKEN = "dGVzdC10b2tlbi1kZS1wcnVlYmE:APA91b_prueba-123";

    @Autowired MockMvc mvc;
    @MockitoBean Avisos avisos;
    @MockitoBean StringRedisTemplate redis;
    @MockitoBean JwtDecoder decodificador;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void sesion() {
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get("ed:2fa:ok:fb-rosa:100")).thenReturn("codigo");
        when(ops.get("ed:persona:fb-rosa")).thenReturn("{\"id\":\"" + ROSA + "\",\"nombre\":\"Rosa\",\"correo\":\"r@x.cl\",\"rol\":\"pasteleria\",\"pasteleriaId\":\"00000000-0000-0000-0000-0000000000b1\"}");
    }

    RequestPostProcessor rosa() { return jwt().jwt(j -> j.subject("fb-rosa").claim("auth_time", 100)); }

    @Test
    void registraYQuitaSoloLoSuyo() throws Exception {
        mvc.perform(post("/notificaciones/dispositivos").with(rosa()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + TOKEN + "\",\"modelo\":\"Samsung S25 Ultra\"}")).andExpect(status().isNoContent());
        verify(avisos).registrar(ROSA, TOKEN, "Samsung S25 Ultra");
        mvc.perform(post("/notificaciones/dispositivos/quitar").with(rosa()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + TOKEN + "\"}")).andExpect(status().isNoContent());
        verify(avisos).quitar(ROSA, TOKEN);
    }

    @Test
    void tokenRaroNoPasa() throws Exception {
        mvc.perform(post("/notificaciones/dispositivos").with(rosa()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"<script>alert(1)</script>xxxxxxxxxxxx\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/notificaciones/dispositivos").with(rosa()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"corto\"}")).andExpect(status().isBadRequest());
        verify(avisos, never()).registrar(any(), any(), any());
    }

    @Test
    void historialYSinSesion() throws Exception {
        when(avisos.historial(ROSA)).thenReturn(List.of(new Avisos.Aviso("a1", "pedido_nuevo", "Pedido nuevo ED-1", "x", "pedido:ED-1", false, java.time.Instant.parse("2026-12-26T12:00:00Z"))));
        when(avisos.sinLeer(ROSA)).thenReturn(1L);
        mvc.perform(get("/notificaciones/avisos").with(rosa()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sinLeer").value(1))
                .andExpect(jsonPath("$.avisos[0].enlace").value("pedido:ED-1"));
        mvc.perform(post("/notificaciones/avisos/leidas").with(rosa())).andExpect(status().isNoContent());
        verify(avisos).marcarLeidas(ROSA);
        // Sin token: 401. Con token pero sin la verificación en dos pasos: 401.
        mvc.perform(get("/notificaciones/avisos")).andExpect(status().isUnauthorized());
        mvc.perform(get("/notificaciones/avisos").with(jwt().jwt(j -> j.subject("fb-rosa").claim("auth_time", 999)))).andExpect(status().isUnauthorized());
    }
}
