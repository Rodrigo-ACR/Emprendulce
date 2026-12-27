# Microservicio de Producción (puerto 8088)

Lo que vive **solo en la app** de las pastelerías: la producción del día (con una sugerencia según las ventas), **Merma Cero** (lo que sobra se arma en packs sorpresa con descuento), **Ganancias** e **Inventario** de insumos.

Java 21 + Spring Boot, igual que los demás. Entra con su propio usuario de PostgreSQL (`ed_produccion`), que solo puede escribir la producción del día, los packs y el inventario (insumos y recetas), y leer productos, precios y pedidos (nunca el RUT).

## Cómo agregarlo a tu base que ya existe (una sola vez)

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\Emprendulce"
powershell -ExecutionPolicy Bypass -File .\infraestructura\claves\agregar-produccion.ps1
```

Para el **Inventario**, después corre una vez `33 inventario en la app.sql` (da los permisos de inventario y deja insumos de prueba):

```powershell
docker compose cp "base-de-datos/postgres/33 inventario en la app.sql" postgres:/tmp/33.sql
docker compose exec postgres psql -U emprendulce -d emprendulce -f /tmp/33.sql
```

El script inventa la clave de `ed_produccion`, crea el usuario, corre `32 produccion del dia.sql`, guarda la clave en el `.env` y levanta el servicio y el BFF. En una instalación nueva lo hace solo el archivo 12 (si el `.env` ya tiene `PG_CLAVE_PRODUCCION`).

## Rutas (por el BFF, todas con sesión de pastelería y verificación en dos pasos)

| Método | Ruta | Qué hace |
|---|---|---|
| GET | /api/produccion/hoy | Lo que hay que hornear hoy, la sugerencia con su gráfico y los productos que se pueden agregar |
| PUT | /api/produccion/hoy/{productoId} | `{"unidades": 4, "hecho": true}`: guarda unidades y "listo" (también agrega uno a mano) |
| DELETE | /api/produccion/hoy/{productoId} | Quita un producto agregado a mano |
| POST | /api/produccion/hoy/listo | Marca todo lo de hoy como listo |
| GET | /api/merma/hoy | Kilos salvados, nivel, productos con precio y los packs de los últimos 7 días |
| POST | /api/merma/vista-previa | `{"sobras": [{"productoId": "...", "cantidad": 4}], "packs": 2}`: cómo quedan los packs (no guarda) |
| POST | /api/merma/packs | Lo mismo más `precio` y `retiroHasta` ("21:00") opcionales: publica los packs |
| DELETE | /api/merma/packs/{id} | Saca de la venta los packs que quedan |
| GET | /api/inventario | Insumos (primero los por acabarse), nivel de la barra, lo que faltaría con los pedidos de mañana y el texto del aviso |
| POST | /api/inventario | `{"nombre": "Huevos", "unidad": "unidad", "stock": 12, "minimo": 30, "costo": 180, "venceEn": null}`: agrega un insumo |
| PUT | /api/inventario/{id} | Lo mismo: edita el insumo |
| POST | /api/inventario/{id}/ajuste | `{"cantidad": -6}`: suma o resta al stock (nunca queda bajo 0) |
| DELETE | /api/inventario/{id} | Borra el insumo y lo saca de las recetas |
| GET | /api/ganancias?mes=2026-12 | Ventas, comisión, lo que recibe la pastelería, ventas por semana, producto más rentable, Merma Cero del mes y próximo pago (sin mes = el actual; hasta 12 meses atrás) |

## Reglas

- **Sugerencia:** promedio de lo vendido los últimos 4 días iguales a hoy (por ejemplo, los últimos 4 sábados). Se sugiere hornear el mayor entre lo pedido y ese promedio. Cuentan los pedidos no cancelados; todo en hora de Chile.
- **Packs:** lo que sobró se reparte en partes iguales (lo que no alcanza para todos queda fuera y se avisa). Precio sugerido: 40 % del original terminado en 90. Se acepta desde 20 % de descuento. Se retira hoy, al menos 30 minutos después de publicar.
- **Kilos salvados:** 150 g por unidad vendida en un pack.
- **Ganancias:** una venta es un pedido pagado que no se canceló, contado el día en que se hizo. Ventas = productos (sin despacho); ganancia = ventas - comisión; lo que recibe la pastelería = ganancia + despacho (el despacho lo hace ella). Las semanas del mes van 1-7, 8-14, 15-21 y 22-fin. Emprendulce paga los viernes.
- **Inventario:** un insumo está por acabarse si el stock es igual o menor al mínimo. Lo que falta para mañana sale de las recetas (`receta_items`) por las unidades de los pedidos que se entregan mañana. La barra se ve llena con el doble del mínimo. Unidades: g, kg, ml, l o unidad. Máximo 200 insumos por pastelería.

## Avisos al celular

Publica en Kafka (tema `produccion.eventos`) y Notificaciones manda el aviso:
- `INSUMO_POR_ACABARSE`: cuando un ajuste deja el stock en el mínimo o menos (y antes estaba sobre él). Una sola vez por cruce.
- `RESUMEN_DEL_DIA`: todos los días a las 8:00 (hora de Chile), solo a las pastelerías activas con pedidos para hoy o insumos por acabarse. La hora se cambia con `RESUMEN_CRON` (formato cron de Spring; `-` lo apaga).

Si Kafka no responde, se anota en el log y la petición sigue igual: un aviso nunca traba a la pastelería.

## Pruebas

```bash
mvn test
```
Usa PostgreSQL y Redis de prueba (ver `src/test/resources/application-prueba.yml`). Los datos de ejemplo los pone una conexión aparte con la cuenta dueña, así el servicio se puede probar con su propio usuario:
`mvn test -Dspring.datasource.username=ed_produccion -Dspring.datasource.password=...`
