# BFF (backend para el frontend)

Spring Cloud Gateway 2026.0 sobre Spring Boot 4.2. Es la única puerta de entrada a la API: **la web y la app le hablan solo al BFF, y el BFF es el único que habla con los microservicios**. Ningún microservicio tiene puerto abierto hacia tu PC.

```
navegador --https--> Caddy --> BFF --> usuarios, catalogo, pedidos, archivos,
                                       postulaciones, reportes, miga
```

## Qué hace

| Tarea | Cómo |
|---|---|
| Repartir | `/api/usuarios/**` va a Usuarios, `/api/catalogo/**` a Catálogo, etc. (le quita el `/api`). Las rutas están en `application.yml` |
| Juntar (rutas propias) | `GET /api/bff/inicio`: la portada completa (categorías, destacados, packs y pastelerías) en una sola respuesta. `GET /api/bff/cuenta`: mis datos, mis pedidos y mi postulación. Pide todo en paralelo con 4 s máximo por microservicio; si uno no responde, esa parte viene vacía y su nombre va en `faltan` |
| Revisar el token | Firma de Google, emisor, vencimiento y que sea de este proyecto (`aud`). Cada microservicio lo vuelve a revisar |
| Cierre de sesión real | Al apretar Salir, Usuarios anota el ingreso como cerrado en Redis (`ed:salida:<uid>:<auth_time>`, 30 días). El BFF rechaza con 401 cualquier token de ese ingreso, aunque Firebase lo renueve |
| Rutas públicas | Solo lecturas (GET) del catálogo, perfiles de pastelerías, fotos públicas y `/api/bff/inicio`. Todo lo demás bajo `/api` pide token; lo que no es `/api` se rechaza |
| Límite de peticiones | Rutas reenviadas: 10 por segundo por IP con ráfagas de 40. Rutas propias: 20 por segundo por IP. Contado en Redis; al pasarse responde 429 |
| IP real | Detrás de Caddy la IP llega en `X-Forwarded-For` (`server.forward-headers-strategy: framework`). Caddy reescribe esa cabecera con la IP verdadera y borra `Forwarded` (que Spring lee primero), así que por https://localhost nadie puede inventar su IP. Ojo: el puerto 8080 queda abierto en 127.0.0.1 para `npm run dev`; ahí no hay Caddy delante, pero solo se alcanza desde tu propio PC |
| CORS | Solo acepta llamadas del navegador desde `ORIGENES` |

## Probado

| Caso | Respuesta |
|---|---|
| Sin token / token de otro proyecto / vencido | 401 |
| Ruta que no es `/api` | 403 |
| `/api/bff/inicio` por https://localhost | 200 con las 4 partes, `faltan` vacío |
| `/api/bff/cuenta` con un microservicio apagado | 200, esa parte en `faltan` |
| Clienta sale y usa el mismo token | 401 |
| Token renovado del mismo ingreso cerrado | 401 |
| Ingreso nuevo después de salir | 200 |

## Variables

| Variable | Ejemplo |
|---|---|
| `FIREBASE_PROJECT_ID` | el id del proyecto |
| `REDIS_HOST` / `REDIS_CLAVE` | `redis` y su clave |
| `USUARIOS_URI`, `CATALOGO_URI`, ... | `http://usuarios:8081` (los pone el docker-compose) |
| `ORIGENES` | `https://localhost,http://localhost:5173` |
