# Emprendulce, claves de Redis

Redis guarda lo que dura poco y se lee muy seguido. Todo tiene tiempo de vida (TTL): si se cae, no se pierde nada importante, porque lo permanente vive en PostgreSQL o MongoDB.

Formato de las claves: `ed:<para qué>:<id>`.

## Verificación en dos pasos

| Clave | Tipo | Dura | Qué guarda |
|---|---|---|---|
| `ed:2fa:codigo:<usuario_id>` | Hash | 10 min | `hash` (SHA-256 del código + sal, nunca el código), `intentos` (parte en 5), `canal` (correo o app) |
| `ed:2fa:reenvio:<usuario_id>` | String | 30 s | Bandera para no reenviar antes de 30 segundos |
| `ed:2fa:bloqueo:<usuario_id>` | String | 15 min | Se crea al fallar 5 veces; mientras exista, no se aceptan códigos |
| `ed:2fa:envios:<usuario_id>` | Contador | 1 hora | Máximo 5 correos de código por hora |
| `ed:2fa:totp-usado:<usuario_id>:<codigo>` | String | 90 s | Evita reutilizar el mismo código de la app autenticadora |

Flujo:

1. La persona escribe correo y contraseña. Firebase Auth los valida.
2. El microservicio de usuarios revisa si el dispositivo es de confianza (`sesiones_dispositivo.confiable_hasta`). Si lo es, entra directo.
3. Si no, genera 6 números al azar con un generador seguro (`SecureRandom` en Java), guarda el hash en `ed:2fa:codigo:<id>` con `EX 600` y publica `seguridad.codigo-solicitado` en Kafka.
4. Notificaciones escucha ese evento y manda el correo 02 con Brevo.
5. Al verificar se compara el hash. Si calza, se borra la clave (un solo uso) y se emite el token de sesión. Si no, `HINCRBY intentos -1`; al llegar a 0 se crea `ed:2fa:bloqueo`.
6. Cada paso queda en `eventos_seguridad` de MongoDB.

Ejemplo:

```
HSET ed:2fa:codigo:3f2a... hash "9c1e..." intentos 5 canal correo
EXPIRE ed:2fa:codigo:3f2a... 600
SET ed:2fa:reenvio:3f2a... 1 EX 30 NX
```

## Sesión y seguridad

| Clave | Tipo | Dura | Qué guarda |
|---|---|---|---|
| `ed:2fa:ok:<uid>:<auth_time>` | String | 30 días | Este ingreso ya pasó el segundo paso. Salir lo borra |
| `ed:salida:<uid>:<auth_time>` | String | 30 días | Ingreso cerrado con Salir: el BFF rechaza todo token de ese ingreso, aunque Firebase lo renueve |
| `ed:sesion:revocada:<jti>` | String | Lo que le quede al token | Tokens cerrados con "Cerrar todas las sesiones" |
| `ed:limite:<ip>:<ruta>` | Contador | 1 min | Límite de peticiones en el BFF (por ejemplo 60 por minuto) |
| `ed:bff:limite:<ip>:<segundo>` | Contador | 2 s | Límite de las rutas propias del BFF (20 por segundo) |
| `ed:login:fallidos:<correo>` | Contador | 15 min | Ingresos fallidos seguidos |
| `ed:recuperar:<token_hash>` | String | 30 min | Enlace de "Crear contraseña nueva", un solo uso |

## Compras

| Clave | Tipo | Dura | Qué guarda |
|---|---|---|---|
| `ed:carrito:<usuario_id>` | Hash | 7 días | `producto:tamaño` → cantidad y personalización (JSON) |
| `ed:pack:reserva:<pack_id>:<usuario_id>` | String | 10 min | Reserva mientras paga, para no vender el mismo pack dos veces |
| `ed:pedido:aceptar:<pedido_id>` | String | 15 min | Al vencer, el job cancela el pedido y devuelve la plata |
| `ed:cotizacion:<id>` | String | 48 horas | Precio respondido, mientras está vigente |

## Caché (lo que más se lee)

| Clave | Tipo | Dura | Qué guarda |
|---|---|---|---|
| `ed:cache:pasteleria:<slug>` | String (JSON) | 10 min | Perfil público con estrellas y color |
| `ed:cache:inicio:<comuna>` | String (JSON) | 5 min | Destacados de la portada |
| `ed:cache:packs:<geohash>` | String (JSON) | 2 min | Packs cerca, por zona |
| `ed:miga:contexto:<usuario_id>` | List | 30 min | Últimos 10 mensajes, para que Miga siga el hilo |
| `ed:miga:limite:<usuario_id>` | Contador | 1 día | Mensajes a Miga por día (protege la cuota gratis del modelo) |

## Reglas

- Redis no se expone a internet: solo lo ven los microservicios dentro de la red de Docker.
- Con contraseña (`requirepass`) y sin comandos peligrosos (`FLUSHALL`, `CONFIG` renombrados).
- Nada de datos personales en claro: ids, hashes y correos enmascarados.
