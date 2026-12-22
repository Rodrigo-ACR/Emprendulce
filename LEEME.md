# Emprendulce, proyecto final

Marketplace de pastelerías emprendedoras: web para clientas, panel para pastelerías, panel de super admin y Miga, la asistente con IA. Todo con herramientas gratis.

## Estructura

```
3.Proyecto/
  frontend/              La web en React (clientas, panel de pastelería y admin)
  bff/                   Backend para el frontend: la ÚNICA puerta a la API
  microservicios/
    usuarios/            Cuentas, roles y verificación en dos pasos
    catalogo/            Productos, packs, pastelerías y reseñas
    pedidos/             Carrito, pagos (Webpay) y estados del pedido
    archivos/            Fotos (.webp) y documentos privados de postulaciones
    notificaciones/      Correos (Kafka + Brevo) y registro en MongoDB
    postulaciones/       Postular una pastelería y la revisión del admin
    reportes/            Resumen, comisiones y moderación del admin
    miga/                Asistente con IA (Python, RAG con pgvector)
  base-de-datos/         SQL de PostgreSQL, colecciones de MongoDB, claves de Redis y diagrama
  infraestructura/
    caddy/Caddyfile      HTTPS forzado y cabeceras de seguridad
    claves/              cambiar-claves.ps1: claves distintas y un usuario de base de datos por servicio
    imagenes-correo/     Imágenes de los correos en Firebase Hosting (HTTPS público)
  archivos/              Fotos y documentos que suben las personas (no van a GitHub)
  docker-compose.yml     Levanta todo
  .env                   Tus claves (cópialo de .env.ejemplo; nunca va a GitHub)
```

## Cómo se comunica

```
navegador --https--> Caddy --+--> frontend (la web construida)
                             |
                             +--> /api --> BFF --> usuarios, catalogo, pedidos, archivos,
                                                   postulaciones, reportes, miga
                                                        |
                                    Kafka (eventos) --> notificaciones
```

- **La web solo habla con el BFF.** Nunca llama directo a un microservicio.
- **Solo el BFF habla con los microservicios.** Ninguno tiene puerto abierto en tu PC; viven en la red interna de Docker.
- Los microservicios se avisan cosas entre ellos por Kafka (por ejemplo "pedido pagado" para mandar el correo), no llamándose directo.
- Todos los puertos abiertos están en 127.0.0.1: nadie de tu red puede entrar.

## Levantar todo

Requisitos: Docker Desktop y Node.js 22 (este último solo para el modo desarrollo).

```
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto"
docker compose up -d --build
```

Abre **https://localhost**. La primera vez el navegador avisa que el certificado no es de confianza: es el certificado local de Caddy. Para que confíe en él (una sola vez):

```
docker compose cp caddy:/data/caddy/pki/authorities/local/root.crt "$env:TEMP\caddy-local.crt"
certutil -user -addstore Root "$env:TEMP\caddy-local.crt"
```

Cierra y vuelve a abrir el navegador.

## Modo desarrollo (cambios al tiro, sin reconstruir)

Con el compose arriba:

```
cd frontend
npm run dev
```

Abre http://localhost:5173. Vite reenvía `/api` al BFF (puerto 8080). Si vas a probar pagos en este modo, pon `URL_WEB=http://localhost:5173` en el `.env` y reinicia `pedidos`.

## Seguridad

| Qué | Cómo |
|---|---|
| HTTPS forzado | Caddy redirige todo http a https. En producción saca un certificado gratis de Let's Encrypt y se activa HSTS (ver el Caddyfile) |
| Cabeceras | CSP (solo scripts propios, conexiones solo a Firebase y la API, formularios solo a Webpay), X-Frame-Options DENY, nosniff, Referrer-Policy, Permissions-Policy |
| Ingreso | Firebase Auth (contraseñas con hash en Google, nunca en nuestra base). El BFF y cada microservicio revisan el token: firma, emisor, proyecto y vencimiento |
| Correo comprobado | Al registrarse llega un enlace; el perfil se crea recién cuando se abre (`email_verified`). Recuperar contraseña con enlace de Firebase |
| Dos pasos | Pastelerías y admin. Códigos guardados como hash, 5 intentos contados de forma atómica en Redis y bloqueo de 15 minutos |
| Sesiones | Salir y "Cerrar las otras" cortan los ingresos en el servidor al tiro. Una sesión de clienta no sirve para el panel cuando pasa a ser pastelería |
| Claves | Todas en `.env`, distintas para cada base, largas y al azar; el `.env` solo lo lee tu usuario de Windows |
| Base de datos | Un usuario de PostgreSQL por microservicio con permisos mínimos; nadie puede borrar tablas ni escribir la auditoría |
| Pagos | Sin doble cobro (un solo pago aprobado por pedido), confirmaciones dudosas se consultan a Transbank y los reembolsos se reintentan. Con `ENTORNO=produccion` no arranca con pagos de prueba |
| Rutas protegidas | Cada microservicio revisa el rol, no solo la web: entrar a /admin siendo clienta da 403 en la API |
| Inyección SQL | Solo consultas con parámetros |
| SSRF | Ningún microservicio pide direcciones que mande la persona; las URL salientes son fijas |
| Archivos | Fotos revisadas como .webp reales y sin metadatos; PDF sin JavaScript; documentos privados solo para el admin |
| Límite de peticiones | En el BFF, por IP real (Caddy borra la cabecera `Forwarded` para que nadie invente su IP) |

## Auditoría de seguridad del 22 de diciembre de 2026

| N.º | Hallazgo | Arreglo |
|---|---|---|
| 1 | Un pedido se podía cobrar dos veces | `terminar` bloquea el pago y el pedido; si el pedido ya no espera pago, no confirma (Transbank reversa solo). Abrir un pago invalida el anterior. Índice único: un pago aprobado por pedido. Migración 11 |
| 2 | Cobros sin resolver | Error al confirmar = "por_confirmar" y la tarea `Conciliacion` consulta a Transbank. Reembolso = "reembolso_pendiente" y se reintenta (1, 2, 4... hasta 60 minutos) |
| 3 | No se comprobaba el correo | Enlace de confirmación y `email_verified` obligatorio para crear el perfil. Se agregó "¿Olvidaste tu contraseña?" |
| 4 | "Cerrar las otras" no cortaba sesiones | Cada cuenta guarda la lista de sus ingresos; el botón los cierra todos menos el actual (el BFF los rechaza) |
| 5 | Clienta pasaba a pastelería sin código | La marca de sesión dice cómo entró; pastelería y admin necesitan "codigo". Aprobar la postulación borra sus marcas |
| 6 | Una sola clave y la cuenta dueña | `infraestructura/claves/cambiar-claves.ps1` y `base-de-datos/postgres/roles/permisos.sql` |
| 7 | Más de 5 intentos con peticiones simultáneas | Script Lua en Redis: descuenta el intento antes de comparar, en una sola operación |
| 8 | IP inventada con `Forwarded` | Caddy borra esa cabecera antes del BFF |
| Antes de publicar | Pago simulado por defecto | `ENTORNO=produccion` exige `WEBPAY_MODO=produccion` y credenciales propias |
| Menores | Radio de despacho, textos de pastelerías en Miga, versiones | El servidor revisa el radio; todo texto de la base llega a Miga como dato; Kafka y firebase-tools con versión fija |

Pendiente para cuando se publique: un dominio propio (Caddy, Brevo y Firebase), Kafka con clave y cifrado, contar en la política de privacidad que los chats con Miga pasan por Groq o Gemini, y borrar los documentos de postulaciones viejas.

## Cada carpeta tiene su LEEME

Con cómo probar ese microservicio, sus rutas y sus variables.
