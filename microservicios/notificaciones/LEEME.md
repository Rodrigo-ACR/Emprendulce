# Microservicio de Notificaciones

Spring Boot 4.2 + Java 21. Escucha los eventos de Kafka, manda los correos con Brevo usando las plantillas de `2.Bocetos\Correos` y los **avisos al celular** de la app de pastelerías con Firebase Cloud Messaging. Todo queda registrado en MongoDB.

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

## Avisos al celular (app de pastelerías)

| Evento | Tema | Aviso |
|---|---|---|
| `PEDIDO_PAGADO` | pedidos.eventos | "Pedido nuevo ED-20512": quién pidió, para cuándo y que lo acepte a tiempo |
| `PEDIDO_POR_VENCER` | pedidos.eventos | "Quedan 5 minutos para aceptar ED-20512" (Pedidos lo manda una sola vez) |
| `PEDIDO_VENCIDO` | pedidos.eventos | "Se canceló ED-20512" a la pastelería, y el correo 18 a la clienta con el motivo |
| `INSUMO_POR_ACABARSE` | produccion.eventos | "Se está acabando: Harina" (cuando un ajuste deja el stock en el mínimo o menos) |
| `RESUMEN_DEL_DIA` | produccion.eventos | A las 8:00: pedidos de hoy, cuántos productos hornear e insumos por acabarse |

Cada aviso queda en la colección `notificaciones` (la campana de la app) aunque el celular esté apagado. Los celulares se guardan en `dispositivos_push` (máximo 5 por persona; un token que Firebase da por inválido se borra solo).

Rutas (por el BFF, con sesión y verificación en dos pasos):

| Método | Ruta | Qué hace |
|---|---|---|
| POST | /api/notificaciones/dispositivos | `{"token": "...", "modelo": "Samsung S25 Ultra"}`: registra el celular |
| POST | /api/notificaciones/dispositivos/quitar | `{"token": "..."}`: lo quita (al cerrar sesión) |
| GET | /api/notificaciones/avisos | Los últimos 50 avisos y cuántos no ha leído |
| POST | /api/notificaciones/avisos/leidas | Marca todos como leídos |

**Llave:** la cuenta de servicio de Firebase va en `infraestructura/claves/firebase/cuenta-servicio.json` (ver el LEEME de esa carpeta). Sin ella, los avisos quedan en modo prueba: se guardan en el historial pero no salen. No usa la librería de Firebase: firma el JWT con Java y llama a la API HTTP v1.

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
| `REDIS_HOST`, `REDIS_CLAVE`, `FIREBASE_PROJECT_ID` | la sesión de las rutas de avisos (igual que los demás servicios) |
| `FCM_CUENTA_SERVICIO` | ruta del JSON de la cuenta de servicio (si no existe = modo prueba) |

## Pruebas

`mvn test` corre 16 pruebas. Además de las de abajo, las de avisos revisan la firma del JWT con la llave pública, que el token de acceso se reutiliza, que un token inválido se borra, el texto de cada aviso y que las rutas piden sesión y validan el token. Las de correos:
- la plantilla 02 queda sin variables sueltas y con el HTML escapado;
- en modo prueba se guarda el archivo con el código en las casillas y la hora de Chile;
- los eventos sin correo solo se registran;
- con llave, el pedido a Brevo lleva la llave, el destinatario y el asunto correctos;
- si Brevo falla, queda registrado como fallido;
- lo que se guarda en MongoDB calza con los validadores.
