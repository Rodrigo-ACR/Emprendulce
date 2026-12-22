# Auditoría de seguridad: Emprendulce

Fecha: 22 de diciembre de 2026
Método: revisión directa del código con los criterios de la skill `security-audit`, sin agentes.

## Resumen

No encontré fallas críticas ni altas. No vi forma de que un visitante anónimo lea datos ajenos, ejecute código o entre a otra cuenta.

| N.º | Hallazgo | Severidad |
|---|---|---|
| 1 | Un pedido se puede cobrar dos veces | Media (alta si se cobra plata real) |
| 2 | Cobros sin resolver: una confirmación incierta queda "rechazada" y un reembolso fallido no se reintenta | Media (alta si se cobra plata real) |
| 3 | No se comprueba que el correo sea de quien se registra | Media |
| 4 | "Cerrar las otras" no corta las sesiones abiertas | Media |
| 5 | Una sesión de clienta pasa a pastelería sin código | Media |
| 6 | PostgreSQL, MongoDB y Redis comparten contraseña, y los servicios usan la cuenta dueña de la base | Media |
| 7 | El límite de 5 intentos del código se puede superar con peticiones simultáneas | Media |
| 8 | El límite de peticiones por IP se evita con la cabecera `Forwarded` | Baja (agrava el 7) |

**Antes de publicar la web:** el pago simulado es el modo por defecto. Mientras siga así, cualquier clienta aprueba su propio pago (ver "Antes de publicar").

## Alcance y límites

- Revisé la configuración de Docker, Caddy y nginx, el BFF, los siete microservicios Java, Miga, los scripts de base de datos y las partes sensibles del frontend (sesión, registro, ingreso, pago, cuenta y archivos privados).
- Los hallazgos salen de leer el código. No ejecuté ataques, pruebas ni la aplicación.
- No hubo una segunda verificación independiente, que la auditoría completa sí incluye.
- No comparé las dependencias con bases de vulnerabilidades conocidas.
- No había historial de git, así que no pude buscar secretos en versiones antiguas.
- El proyecto no tiene modelo de amenazas. Supuse cuatro atacantes: visitante anónimo, clienta, pastelería y alguien con una contraseña o sesión robada.

## Hallazgos

### 1. Un pedido se puede cobrar dos veces

**Dónde:** `Pagos.java:45-57` y `69-92` (pedidos); `base-de-datos/postgres/04 triggers.sql:216-227`

`iniciar` permite abrir varios pagos para el mismo pedido pendiente. `terminar` confirma cada uno con Transbank sin mirar si el pedido sigue pendiente. El trigger también aprueba el segundo pago y emite otra boleta, aunque el pedido ya no cambie de estado.

**Qué puede pasar:** una clienta abre el pago en dos pestañas y completa ambos: se le cobra dos veces. Si el pedido se canceló y reembolsó entre medio, el segundo cobro queda sin devolución automática. Solo ocurre con Webpay. Hoy el código solo admite el modo simulado y el ambiente de pruebas de Transbank, así que no hay plata real en juego.

**Arreglo:** en `terminar`, bloquear también la fila del pedido (`for update of g, pe`) y, si no está en `pendiente_pago`, marcar el pago como rechazado sin confirmarlo con Transbank. En `iniciar`, invalidar los pagos "iniciado" anteriores.

### 2. Cobros sin resolver

**Dónde:** `Pagos.java:81-86` y `127-141`; `Vencimientos.java:28-37`; `PedidosControlador.java:62-67`

- **Confirmación incierta:** cualquier error al confirmar, incluso un corte de red, marca el pago como "rechazado". Transbank pudo haberlo autorizado.
- **Reembolso fallido:** el pedido se cancela primero. Si Transbank falla, el error solo queda en el log y nada lo reintenta.

**Qué puede pasar:** la clienta paga y se queda sin pedido o sin devolución, y nadie se entera.

**Arreglo:** ante un error, dejar el pago como "por confirmar" y consultar su estado en Transbank antes de decidir. Para los reembolsos, guardar un estado "reembolso pendiente" y reintentarlo con una tarea programada.

### 3. No se comprueba que el correo sea de quien se registra

**Dónde:** `Sesiones.java:43-64` (usuarios); `frontend/src/hooks/useSesion.jsx`, función `registrar`

El comentario de la línea 52 dice que Firebase ya validó el correo. Con correo y contraseña, Firebase no comprueba que sea tuyo: informa ese dato en `email_verified`, y el proyecto no lo revisa ni manda el correo de verificación.

**Qué puede pasar:** alguien se registra con el correo de otra persona. La dueña real no puede crear su cuenta y recibe correos que no pidió.

**Arreglo:** mandar `sendEmailVerification` al registrarse y exigir `email_verified = true` antes de crear el perfil. Hay que renovar el token después de verificar.

**Relacionado:** la web dice "Ingresa o recupera tu contraseña", pero no encontré esa función en el frontend.

### 4. "Cerrar las otras" no corta las sesiones abiertas

**Dónde:** `UsuarioControlador.java:84-89`; `Sesiones.java:132-138`; `Dispositivos.java:57-63`

El botón solo quita la confianza a los dispositivos. La marca de sesión verificada en Redis (`ed:2fa:ok:<uid>:<auth_time>`, 30 días) no se borra.

**Qué puede pasar:** una persona nota un acceso extraño y presiona el botón. Quien ya estaba dentro sigue dentro.

**Arreglo:** borrar las marcas de los demás ingresos de esa cuenta. Conviene guardar sus claves en un conjunto por usuario, para no recorrer todo Redis. También sirve revocar los tokens con Firebase Admin.

### 5. Una sesión de clienta pasa a pastelería sin código

**Dónde:** `Sesiones.java:71-76` (usuarios); `Postulaciones.java:167-168`; los `FiltroSesion.java` y `FiltroPanel.java`

Una clienta sin dos pasos queda marcada como verificada al entrar. Al aprobarse su postulación cambia el rol, pero la marca sigue sirviendo.

**Qué puede pasar:** alguien que entró con la contraseña robada antes de la aprobación obtiene el panel de la pastelería sin código, por hasta 30 días. La regla de dos pasos obligatorios no se cumple en ese caso.

**Arreglo:** borrar las marcas de sesión de la cuenta al aprobar la postulación. Otra opción es guardar en la marca si hubo código y exigirlo en los roles de pastelería y admin.

### 6. Una sola contraseña para las tres bases de datos

**Dónde:** `.env` (`PG_CLAVE`, `MONGO_CLAVE`, `REDIS_CLAVE`); `docker-compose.yml:27-55` y las variables de cada servicio

Las tres claves son iguales y tienen 11 caracteres. Además, los servicios entran a PostgreSQL con la cuenta dueña de la base.

**Qué puede pasar:** si un solo servicio queda comprometido o se filtra una clave, se abren todas las bases. Con acceso a Redis también se pueden crear marcas de sesión verificada. Lo reduce que los puertos solo escuchan en tu PC.

**Arreglo:** usar tres claves largas, distintas y al azar. Crear un usuario de PostgreSQL por servicio, solo con los permisos que necesita. Restringir además los permisos del archivo `.env` en Windows, que hoy pueden leer todos los usuarios del PC.

### 7. El límite de 5 intentos del código se puede superar

**Dónde:** `CodigoDosPasos.java:67-93`

El código se compara primero y el intento se descuenta después. Muchas peticiones simultáneas alcanzan a comparar antes de que llegue el bloqueo.

**Qué puede pasar:** quien ya tiene la contraseña prueba más de 5 códigos por ronda. Sigue siendo difícil acertar entre un millón, con un máximo de 5 envíos por hora y bloqueo de 15 minutos.

**Arreglo:** descontar el intento con `HINCRBY` antes de comparar y rechazar si el resultado es menor que 0. Lo ideal es hacer todo en un script Lua, para que sea una sola operación.

### 8. El límite por IP se evita con la cabecera `Forwarded`

**Dónde:** `bff/src/main/resources/application.yml:5`; `SeguridadConfig.java:84-88`; `LimiteAgregados.java:34`; `Caddyfile:44-46`

El BFF está configurado para usar las cabeceras de reenvío. Spring mira `Forwarded` antes que `X-Forwarded-For`; lo comprobé en la librería spring-web 7.0.7 instalada en tu PC. El Caddyfile no elimina `Forwarded`.

**Qué puede pasar:** alguien manda una IP inventada en cada petición y nunca llega al límite. No lo probé contra la aplicación.

**Arreglo:** en el Caddyfile:

```
handle /api/* {
	reverse_proxy bff:8080 {
		header_up -Forwarded
	}
}
```

También hay que corregir `bff/LEEME.md:20`, que dice que la IP no se puede falsificar.

## Antes de publicar

- **Pago simulado:** `docker-compose.yml:249` y el `application.yml` de pedidos usan `simulado` si falta `WEBPAY_MODO`, y tu `.env` no lo define. Para una demo está bien. En producción, el servicio no debería arrancar en ese modo. Falta además un modo de producción de Webpay.
- **HTTPS:** activar HSTS y quitar `local_certs`, como ya indica el Caddyfile.
- **Kafka:** no tiene contraseña ni cifrado, y los códigos de dos pasos pasan en texto claro. Hoy solo es accesible desde Docker y tu PC.
- **Datos personales:** el nombre, los chats y las notas de alergia llegan a Groq o Gemini. Hay que decirlo en la política de privacidad.

## Mejoras menores

- **PDF:** la revisión (`Pdf.java:17`) busca palabras prohibidas y se puede esquivar con texto codificado o comprimido. El admin debería abrir esos archivos con cuidado.
- **Documentos de postulaciones:** no se borran nunca y cada cuenta puede ocupar cerca de 100 MB.
- **Miga:** los textos que escriben las pastelerías (historia, descripciones) llegan al modelo sin marcarse siempre como datos. Podrían influir en sus respuestas, aunque sus herramientas solo leen.
- **Despacho:** el servidor no comprueba el radio de despacho al crear el pedido.
- **Versiones:** `apache/kafka:latest` y `firebase-tools@latest` pueden cambiar sin aviso. Conviene fijarlas.
- **Restos:** las variables `MINIO_*` del `.env` no se usan. Las carpetas `correos-de-prueba` y `archivos` contienen datos personales: no las incluyas al entregar o compartir el proyecto.

## Lo que está bien hecho

- Las consultas SQL que revisé usan parámetros.
- Pedidos, productos, direcciones y archivos comprueban a su dueña.
- El total del pedido lo calcula el servidor, no el navegador.
- Las funciones de admin comprueban el rol en el servidor.
- El BFF y los servicios validan el token de Firebase.
- Los códigos de dos pasos se guardan como hash, y salir invalida la sesión en el servidor.
- Las fotos se validan y se guardan con nombres al azar.
- El frontend no usa `innerHTML` ni `eval`, y no guarda tokens en `localStorage`.
- La web tiene una política de contenido (CSP) estricta para scripts.

## Orden sugerido

1. Rápidos: el 8 (una línea en Caddy), el 6 (claves distintas) y el 7.
2. Sesiones: el 4 y el 5 juntos, porque ambos borran las mismas marcas.
3. Registro: el 3.
4. Pagos: el 1 y el 2, obligatorios antes de cobrar plata real.

Al cambiar las claves del punto 6, PostgreSQL y MongoDB conservan la antigua en sus datos: hay que cambiarla también dentro de cada base, no solo en el `.env`.
