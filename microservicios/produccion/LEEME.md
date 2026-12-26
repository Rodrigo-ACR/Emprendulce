# Microservicio de Producción (puerto 8088)

Lo que vive **solo en la app** de las pastelerías: la producción del día (con una sugerencia según las ventas) y **Merma Cero** (lo que sobra se arma en packs sorpresa con descuento).

Java 21 + Spring Boot, igual que los demás. Entra con su propio usuario de PostgreSQL (`ed_produccion`), que solo puede escribir la producción del día y los packs, y leer productos, precios y pedidos (nunca el RUT).

## Cómo agregarlo a tu base que ya existe (una sola vez)

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\Emprendulce"
powershell -ExecutionPolicy Bypass -File .\infraestructura\claves\agregar-produccion.ps1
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

## Reglas

- **Sugerencia:** promedio de lo vendido los últimos 4 días iguales a hoy (por ejemplo, los últimos 4 sábados). Se sugiere hornear el mayor entre lo pedido y ese promedio. Cuentan los pedidos no cancelados; todo en hora de Chile.
- **Packs:** lo que sobró se reparte en partes iguales (lo que no alcanza para todos queda fuera y se avisa). Precio sugerido: 40 % del original terminado en 90. Se acepta desde 20 % de descuento. Se retira hoy, al menos 30 minutos después de publicar.
- **Kilos salvados:** 150 g por unidad vendida en un pack.

## Pruebas

```bash
mvn test
```
Usa PostgreSQL y Redis de prueba (ver `src/test/resources/application-prueba.yml`). Los datos de ejemplo los pone una conexión aparte con la cuenta dueña, así el servicio se puede probar con su propio usuario:
`mvn test -Dspring.datasource.username=ed_produccion -Dspring.datasource.password=...`
