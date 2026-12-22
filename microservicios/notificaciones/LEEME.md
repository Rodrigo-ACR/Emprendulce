# Microservicio de Notificaciones

Spring Boot 4.2 + Java 21. Escucha los eventos de Kafka y manda los correos con Brevo usando las plantillas de `2.Bocetos\Correos`. Todo queda registrado en MongoDB.

## Qué hace con cada evento

Hoy escucha el tema `seguridad.eventos`, que publica Usuarios.

| Evento | Correo | Registro en MongoDB (`eventos_seguridad`) |
|---|---|---|
| `USUARIO_REGISTRADO` | 01 Bienvenida | |
| `CODIGO_SOLICITADO` | 02 Código de verificación | `codigo_enviado` |
| `DISPOSITIVO_NUEVO` | 03 Nuevo inicio de sesión | `dispositivo_nuevo` |
| `DOS_PASOS_ACTIVADA` | 15 Verificación activada | `dos_pasos_activada` |
| `DOS_PASOS_DESACTIVADA` | | `dos_pasos_desactivada` |
| `CODIGO_FALLIDO` | | `codigo_fallido` |
| `BLOQUEO_15_MIN` | | `bloqueo_15_min` |
| `SESIONES_CERRADAS` | | `sesiones_cerradas` |

Cada correo queda en `correos_enviados`, con el destinatario enmascarado (`ca****@gmail.com`), la plantilla y si salió bien o falló. Los correos de pedidos, cotizaciones y postulaciones se suman cuando existan esos servicios.

## Modo prueba y modo real

| | Cómo se activa | Qué pasa |
|---|---|---|
| Modo prueba | Sin `BREVO_API_KEY` | No manda nada: guarda cada correo como `.html` en `correos-de-prueba`, para abrirlo con el navegador |
| Modo real | Con `BREVO_API_KEY` | Lo manda con Brevo (plan gratis: 300 correos al día) |

## Seguridad

- Los datos que van dentro del correo se escapan: un nombre como `<script>` se ve como texto y no se ejecuta.
- El código y el correo completo nunca se escriben en los logs.
- Si Brevo falla, reintenta 3 veces con 2 segundos de espera y deja el fallo registrado.
- Un mensaje que no es JSON se descarta.

## Variables

| Variable | Ejemplo |
|---|---|
| `KAFKA` | `kafka:29092` |
| `MONGO_URI` | `mongodb://usuario:clave@mongo:27017/emprendulce?authSource=admin` |
| `BREVO_API_KEY` | la llave de Brevo (vacía = modo prueba) |
| `REMITENTE_CORREO` | un correo verificado en Brevo |
| `URL_WEB` | `http://localhost:5173` |
| `URL_IMAGENES` | dónde están las imágenes de los correos |

## Pruebas

`mvn test` corre 6 pruebas:
- la plantilla 02 queda sin variables sueltas y con el HTML escapado;
- en modo prueba se guarda el archivo con el código en las casillas y la hora de Chile;
- los eventos sin correo solo se registran;
- con llave, el pedido a Brevo lleva la llave, el destinatario y el asunto correctos;
- si Brevo falla, queda registrado como fallido;
- lo que se guarda en MongoDB calza con los validadores.
