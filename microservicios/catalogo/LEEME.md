# Microservicio de Catálogo

Spring Boot 4.2 + Java 21, con SQL directo sobre PostgreSQL y PostGIS. Pastelerías, productos, tamaños, alérgenos, categorías y packs sorpresa.

## Rutas públicas (sin cuenta)

| Ruta | Qué devuelve |
|---|---|
| `GET /catalogo/categorias` | Las 6 categorías (el navegador las guarda 1 hora) |
| `GET /catalogo/alergenos` | Los alérgenos |
| `GET /catalogo/productos` | Buscador. Filtros: `q`, `categoria`, `vegano`, `sinGluten`, `precioMax`, `lat` + `lng` + `km`, `orden` (`estrellas`, `precio_asc`, `precio_desc`, `cercania`), `pagina`, `tamano` (máximo 24) |
| `GET /catalogo/productos/{id}` | Detalle con tamaños, alérgenos y la pastelería |
| `GET /catalogo/packs` | Packs sorpresa vigentes cerca (sin ubicación: la plaza de Puente Alto) |
| `GET /pastelerias` | Pastelerías activas, con distancia si viene un punto |
| `GET /pastelerias/{slug}` | Perfil: historia, fotos, horarios, productos y las 5 reseñas más nuevas |

Nunca devuelve datos privados: ni RUT, ni teléfono, ni el usuario dueño.

## Rutas del panel (pastelería con dos pasos)

| Ruta | Qué hace |
|---|---|
| `GET /catalogo/panel/productos` | Mis productos, también los pausados |
| `GET /catalogo/panel/productos/{id}` | Un producto mío para editarlo |
| `POST /catalogo/panel/productos` | Crear (con tamaños y alérgenos) |
| `PUT /catalogo/panel/productos/{id}` | Editar |
| `PATCH /catalogo/panel/productos/{id}/visible` | Pausar o mostrar |
| `DELETE /catalogo/panel/productos/{id}` | Eliminar (borrado suave) |

`FiltroPanel` revisa antes de cada ruta: token de Firebase, que el ingreso pasó los dos pasos (la marca de Usuarios en Redis) y que la cuenta sea de una pastelería activa. Cada consulta lleva `pasteleria_id`, así una pastelería nunca puede leer ni cambiar productos de otra. Los cambios quedan en la tabla `auditoria` con el uid de quien los hizo.

## Seguridad

- Todo valor va como parámetro del SQL (`:nombre`), nunca pegado: sin inyección. El orden se elige de una lista fija.
- Nombres sin `<` ni `>`; la descripción se guarda sin etiquetas HTML.
- Precios entre $500 y $1.000.000, máximo 6 tamaños, sin nombres de tamaño repetidos.
- Producto ajeno o inexistente: el mismo 404, para no dar pistas.

## Pruebas

`mvn test` corre 8 pruebas contra PostgreSQL (con los datos 05 y 07) y Redis de verdad: categorías, buscador con cada filtro, cercanía, texto malicioso, detalle, perfil sin datos privados, panel (sin token, sin dos pasos, clienta, pastelería), crear con auditoría, validaciones, editar tamaños, otra pastelería bloqueada, pausar y eliminar.
