# Microservicio de Usuarios

Spring Boot 4.2 + Java 21. Registro, inicio de sesión y verificación en dos pasos.
No guarda contraseñas: de eso se encarga Firebase Auth. Este servicio solo revisa el token que entrega Firebase.

## Rutas

Todas piden `Authorization: Bearer <token de Firebase>`. Las marcadas con "Sí" piden además haber pasado los dos pasos.

| Método | Ruta | Pide 2 pasos | Qué hace |
|---|---|---|---|
| GET | `/usuarios/yo` | No | Quién soy y si este ingreso ya está verificado |
| POST | `/usuarios/registro` | No | Crea la cuenta de una clienta (nombre, teléfono, ofertas) |
| POST | `/usuarios/sesion` | No | Después de la contraseña: dice si hace falta el código y lo manda |
| POST | `/usuarios/dos-pasos/reenviar` | No | Otro código (cada 30 s, máximo 5 por hora) |
| POST | `/usuarios/dos-pasos/verificar` | No | Revisa el código; con `confiarDispositivo` deja una cookie por 30 días |
| PATCH | `/usuarios/yo/dos-pasos` | Sí | Activa o apaga los dos pasos (las pastelerías no pueden apagarlos) |
| POST | `/usuarios/yo/cerrar-sesiones` | Sí | Quita la confianza a todos los dispositivos |
| GET | `/actuator/health` | Sin token | Para saber si el servicio está vivo |

Los errores siempre vuelven como `{"mensaje": "..."}`, sin detalles internos.

## Cómo funciona la verificación

1. Firebase valida correo y contraseña y entrega un token firmado por Google.
2. `POST /usuarios/sesion` revisa el token. Si la cuenta tiene los dos pasos (las pastelerías y el admin siempre) y el dispositivo no es de confianza:
   - genera 6 números con `SecureRandom`,
   - guarda en Redis solo su HMAC-SHA256 por 10 minutos (`ed:2fa:codigo:<id>`),
   - publica `CODIGO_SOLICITADO` en Kafka (`seguridad.eventos`) para que Notificaciones mande el correo 02.
3. `POST /usuarios/dos-pasos/verificar` compara en tiempo constante. 5 errores bloquean 15 minutos. Si calza, el código se borra y el ingreso queda marcado como verificado (`ed:2fa:ok:<uid>:<auth_time>`).
4. Cada paso publica un evento: `CODIGO_FALLIDO`, `BLOQUEO_15_MIN`, `DISPOSITIVO_NUEVO` (correo 03), `DOS_PASOS_ACTIVADA` (correo 15), `SESIONES_CERRADAS`.

## Variables de entorno

| Variable | Ejemplo |
|---|---|
| `DB_URL` | `jdbc:postgresql://postgres:5432/emprendulce` |
| `DB_USUARIO` / `DB_CLAVE` | las de PostgreSQL |
| `REDIS_HOST` / `REDIS_CLAVE` | `redis` y su clave |
| `KAFKA` | `kafka:29092` |
| `FIREBASE_PROJECT_ID` | el id de tu proyecto de Firebase |
| `CODIGO_SECRETO` | 32 caracteres o más, al azar |

## Pruebas

`src/test/.../FlujoDosPasosTest.java` prueba 11 casos contra PostgreSQL y Redis de verdad: sin token, código pedido, ruta protegida sin verificar, reenvío antes de tiempo, código malo, código bueno con dispositivo de confianza, código de un solo uso, pastelería que intenta apagar los dos pasos, dispositivo de confianza, bloqueo a los 5 errores y registro (nombre con HTML, cuenta repetida, correo repetido con otras mayúsculas).

```
mvn test
```

## Marcas de sesión (auditoría 4, 5 y 7)

- `ed:2fa:ok:<uid>:<auth_time>` guarda cómo entró ese ingreso: `codigo`, `dispositivo` (de confianza) o `directo` (clienta sin dos pasos). Pastelerías y admin necesitan `codigo` o `dispositivo` en todos los microservicios, así que una marca de cuando era clienta no sirve para el panel.
- `ed:2fa:ingresos:<uid>` es la lista de ingresos de la cuenta. "Cerrar las otras" cierra todos menos el actual (igual que Salir: el BFF los rechaza) y aprobar una postulación borra las marcas de la persona.
- El código se revisa con un script Lua en Redis: descuenta el intento antes de comparar, en una sola operación, así 30 intentos simultáneos no pasan de 5.
- Registrarse exige `email_verified = true` en el token de Firebase.
