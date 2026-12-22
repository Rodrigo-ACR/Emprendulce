# Microservicio de Reportes (puerto 8087)

Todo lo que ve y modera el súper admin en **/admin**, más una sola cosa para cualquier persona con cuenta: reportar una reseña.

## Cómo levantarlo

Primero agrega las columnas de reseñas reportadas a tu base (una sola vez):

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto"
docker cp "postgres\10 resenas reportadas.sql" ed-postgres:/tmp/10.sql
docker exec ed-postgres psql -U emprendulce -d emprendulce -f /tmp/10.sql
docker compose up -d --build reportes catalogo bff
```

## Rutas (por el BFF, todas con sesión)

| Método | Ruta | Quién | Qué hace |
|---|---|---|---|
| GET | /api/reportes/admin/resumen | Admin | Cifras del mes, ventas por semana, reclamos, Merma Cero y el resumen escrito |
| GET | /api/reportes/admin/comisiones?periodo=semana, mes o anio | Admin | Comisiones y lo que hay que pagar a cada pastelería, y ventas por categoría |
| GET | /api/reportes/admin/pastelerias?q=&estado= | Admin | Pastelerías con sus cifras del mes |
| PATCH | /api/reportes/admin/pastelerias/{id} | Admin | `{"verificada": true}` o `{"estado": "suspendida"}` / `"activa"` |
| GET | /api/reportes/admin/resenas | Admin | Reseñas reportadas por revisar |
| PATCH | /api/reportes/admin/resenas/{id} | Admin | `{"accion": "ocultar"}` o `{"accion": "mantener"}` |
| POST | /api/reportes/resenas/{id}/reportar | Cualquiera con cuenta | `{"motivo": "Publicidad"}` |

## Reglas

- **Una venta** es un pedido pagado que no se canceló. Los periodos se cortan en hora de Chile.
- **A pagar** a una pastelería = productos vendidos menos la comisión, más el despacho (que es suyo).
- **Reclamos** (30 días): pedidos que la pastelería rechazó o dejó vencer, más las reseñas de 1 o 2 estrellas.
- **Merma Cero**: kilos estimados de cada pack multiplicados por los packs vendidos.
- **El resumen escrito** ("Resumen de Miga") se arma con esas cifras, sin modelo de IA, así no puede inventar nada.
- **Suspender** una pastelería la saca del catálogo, de Miga y de los pedidos nuevos (todos filtran por "activa"). Los pedidos que ya tiene siguen su curso.
- **Reportar no esconde** la reseña: solo la marca para el admin. Si no, cualquiera podría borrar reseñas reportándolas. Al **ocultarla**, deja de contar en las estrellas (el trigger recalcula el promedio). Si se **mantiene**, ya no se puede volver a reportar. Cada persona puede hacer como máximo 10 reportes al día.
- Todo cambio queda con el id del admin para la auditoría.

## Pruebas

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\servicios\reportes"
mvn test
```
