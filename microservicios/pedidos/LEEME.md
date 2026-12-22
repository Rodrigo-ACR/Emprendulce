# Microservicio de Pedidos y pagos (puerto 8083)

Se encarga de crear los pedidos, cobrarlos con Webpay Plus, mover su estado (pagado, aceptado, preparando, listo, en camino, entregado) y avisar a Notificaciones por Kafka (tema `pedidos.eventos`).

La web nunca habla directo con este servicio: todo pasa por el BFF (`http://localhost:8080/api/pedidos/...` y `/api/pagos/...`).

## Cómo levantarlo

Desde `3.Proyecto` (la raíz):

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto"
docker compose up -d --build pedidos bff notificaciones
```

## Rutas

| Método | Ruta (por el BFF) | Quién | Qué hace |
|---|---|---|---|
| POST | /api/pedidos | Clienta | Crea el pedido. Los precios salen de la base, no de la web. |
| GET | /api/pedidos/mios | Clienta | Sus pedidos |
| GET | /api/pedidos/direcciones | Clienta | Sus direcciones guardadas |
| GET | /api/pedidos/{codigo} | Clienta o pastelería del pedido | Detalle e historial |
| GET | /api/pedidos/panel | Pastelería | Tablero de pedidos |
| GET | /api/pedidos/panel/ajustes | Pastelería | Tiempo que tiene para aceptar pedidos |
| PATCH | /api/pedidos/panel/ajustes | Pastelería | Cambia ese tiempo: 15, 30, 60, 120 o 240 minutos |
| PATCH | /api/pedidos/panel/{codigo}/estado | Pastelería | Cambia el estado (si cancela un pedido pagado, se reembolsa) |
| POST | /api/pagos | Clienta | Inicia el pago y devuelve token y url |
| GET/POST | /api/pagos/webpay/retorno | Transbank | Vuelta de Webpay (pública, sin sesión) |
| GET/POST | /api/pagos/simulado/{token} | Clienta | Página de pago de prueba (solo modo simulado) |

## Reglas que revisa el servidor

- Un pedido es de una sola pastelería, con 1 a 20 unidades por producto.
- La entrega debe ser al menos 2 horas después (o los días de anticipo del producto) y como máximo 30 días.
- Solo la dueña del pedido y su pastelería pueden verlo; para cualquier otra persona responde 404.
- Los pasos de estado siguen un orden fijo y un retiro no puede pasar por "en camino".
- Cada pastelería elige cuánto tiempo tiene para aceptar (15 minutos por defecto). Si no acepta a tiempo (`aceptar_antes`), una tarea que corre cada minuto cancela el pedido y devuelve la plata. El cambio de tiempo vale para los pedidos que se paguen después.
- Una pastelería no se puede comprar a sí misma.
- Confirmar un pago dos veces no cobra dos veces.

## Modos de pago

En el `.env` de la raíz (`3.Proyecto`):

- `WEBPAY_MODO=simulado` (lo normal): no necesita internet. La web muestra una página que dice "Pago de prueba" con los botones Aprobar y Rechazar.
- `WEBPAY_MODO=integracion`: usa el ambiente de pruebas real de Transbank, con sus credenciales públicas de prueba (código 597055555532). No se cobra plata de verdad.

Después de cambiarlo: `docker compose up -d pedidos`.

### Tarjetas de prueba de Transbank (modo integracion)

| Tarjeta | Número | CVV | Resultado |
|---|---|---|---|
| VISA | 4051 8856 0044 6623 | 123 | Aprobada |
| MASTERCARD | 5186 0595 5959 0568 | 123 | Rechazada |

Fecha de vencimiento: cualquiera futura. Cuando pida autenticarse: RUT 11.111.111-1, clave 123.

## Pruebas

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\servicios\pedidos"
mvn test
```

Las pruebas usan el perfil `prueba` (Postgres local y Redis de prueba), igual que Catálogo.

## Estados del pago (auditoría 1 y 2)

| Estado | Qué significa |
|---|---|
| `iniciado` | Se abrió el pago en Webpay. Abrir otro pago del mismo pedido lo invalida |
| `aprobado` | Transbank autorizó el monto correcto. Solo puede haber uno por pedido (índice único en la base) |
| `rechazado` | No se autorizó, se anuló, o el pedido ya no esperaba pago (en ese caso no se confirma y Transbank lo reversa solo) |
| `por_confirmar` | Transbank no respondió al confirmar. La tarea `Conciliacion` le pregunta cada minuto cómo quedó. Mientras, no se deja pagar de nuevo |
| `reembolso_pendiente` | Hay que devolver la plata. Se reintenta con espera creciente (1, 2, 4... hasta 60 minutos); a los 24 intentos queda para revisar a mano |
| `reembolsado` | Se devolvió la plata y se avisó a la clienta |

`ENTORNO=produccion` impide arrancar con `WEBPAY_MODO` simulado o de integración, y `produccion` exige `WEBPAY_CODIGO` y `WEBPAY_LLAVE` propios. Al crear un pedido con despacho, el servidor revisa que la dirección esté dentro del radio de la pastelería.
