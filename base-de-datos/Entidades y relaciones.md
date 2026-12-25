# Emprendulce, entidades y relaciones

## Por qué tres motores

| Motor | Para qué | Por qué ese |
|---|---|---|
| PostgreSQL + PostGIS + pgvector | Usuarios, pastelerías, catálogo, pedidos, pagos, reseñas y el conocimiento de Miga | Los datos tienen relaciones fuertes y reglas de plata: necesitan transacciones y llaves foráneas. PostGIS calcula distancias (packs cerca) y pgvector busca por significado (Miga) sin pagar otro servicio |
| MongoDB | Conversaciones de Miga, notificaciones, correos enviados, bitácora de seguridad, historial de merma | Documentos que cambian de forma, crecen rápido y se borran solos con el tiempo (índices TTL) |
| Redis | Códigos de la verificación en dos pasos, carrito, reservas, límites y caché | Datos que duran segundos o minutos y se leen muchísimo |

## Entidades de PostgreSQL

Los nombres de las tablas van en minúscula y sin tildes, como en el código.

Cada tabla vive en el esquema de su microservicio (`usuarios`, `catalogo`, `archivos`, `pedidos`, `inventario`, `merma`, `postulaciones`, `miga`, `auditoria`). Así cada servicio escribe solo en lo suyo y los datos sensibles (RUT, teléfono, secreto de dos pasos) no los puede leer otro servicio. Las llaves foráneas entre esquemas siguen funcionando igual. El detalle de cada tabla con su esquema está en `1.Documentacion\Documentacion Bases de Datos\Emprendulce bases de datos.txt`.

### Usuarios (microservicio de usuarios)

**usuarios**: toda persona con cuenta: clienta, pastelería o admin. La contraseña no se guarda aquí, la guarda Firebase Auth (plan Spark, gratis); aquí va el `firebase_uid`. Guarda el avatar (cuál y los colores editados), si tiene la verificación en dos pasos activa y con qué método. Regla: una pastelería no puede tenerla apagada.

**codigos_respaldo**: 8 códigos de un solo uso por persona, para entrar si pierde el celular. Se guarda solo el hash.

**sesiones_dispositivo**: dónde tiene sesión abierta cada persona. Sirve para el correo "Nuevo ingreso a tu cuenta", el botón "Cerrar las otras" y el "Confiar en este dispositivo por 30 días".

**direcciones**: las direcciones guardadas de la clienta, con su punto en el mapa. Solo una puede ser la principal.

### Pastelerías

**postulaciones**: la solicitud para vender. Pasa por recibida, en revisión, aprobada o rechazada. Si se rechaza, el motivo es obligatorio (lo usa el correo 12). Solo un admin puede aprobar o rechazar.

**pastelerias**: la tienda: nombre, RUT, historia, foto del chef y del local, tema, ubicación, radio y costo de despacho, sello verificado, promedio de estrellas (lo calcula un trigger), nivel Merma Cero de la semana y su comisión.

**horarios**: un horario por día de la semana.

### Catálogo e inventario

**categorias**: tortas, pasteles, cupcakes, galletas, kuchen, veganos.

**productos**: lo que vende cada pastelería. Marca si es vegano, sin gluten o personalizable (aparece en el armador). Tiene un `embedding` para que Miga lo encuentre aunque la clienta lo pida con otras palabras.

**tamanos_producto**: cada producto tiene uno o más tamaños con su precio.

**alergenos** y **producto_alergenos**: relación muchos a muchos. Miga y el filtro de la web los usan para no recomendar algo con frutos secos a quien avisó alergia.

**favoritos**: relación muchos a muchos entre clientas y productos.

**ingredientes** y **receta_items**: el inventario de cada pastelería y cuánto de cada ingrediente lleva un producto. Cuando un pedido pasa a "preparando", se descuenta solo.

**packs_merma**: los packs sorpresa de Merma Cero, con precio original, precio rebajado, cuántos quedan y el horario de retiro.

### Pedidos y pagos

**pedidos**: código ED-xxxxx, clienta, pastelería, estado, retiro o despacho, fecha de entrega, montos (los calcula un trigger), alergia avisada y el plazo de 15 minutos para aceptar.

**pedido_items**: lo que lleva el pedido. Cada línea es un producto con tamaño o un pack sorpresa, nunca las dos cosas. Guarda copia del nombre y del precio por si después cambian, y la personalización (texto en la torta, cambios del armador).

**pedido_estados**: historial de cada cambio de estado. Alimenta la pantalla de seguimiento y los correos.

**cotizaciones**: tortas armadas con cambios grandes. La pastelería responde con precio y mensaje, y la cotización vale 48 horas. Si la clienta acepta, se crea el pedido.

**pagos**: el pago en Webpay o Mercado Pago (en modo de pruebas). Nunca guarda datos de la tarjeta, solo la referencia del proveedor. Al aprobarse se asigna el número de boleta.

### Reseñas, Miga y auditoría

**resenas**: una por pedido, de 1 a 5 estrellas, solo si el pedido se entregó y es de esa clienta. La pastelería puede responder. El admin puede ocultarla.

**miga_documentos**: lo que Miga sabe (preguntas frecuentes, políticas, productos, recetas), partido en trozos con su vector. Miga busca los 5 más parecidos a la pregunta y responde solo con eso (RAG).

**auditoria**: quién cambió qué en productos, pastelerías, postulaciones, roles, verificación en dos pasos y pagos. La llena un trigger.

## Relaciones principales

| Relación | Tipo | Se lee |
|---|---|---|
| usuarios a direcciones | 1 a muchos | Una clienta guarda varias direcciones |
| usuarios a pastelerias | 1 a 1 | Una cuenta de pastelería tiene una sola tienda |
| postulaciones a pastelerias | 1 a 1 | Una tienda nace de una postulación aprobada |
| pastelerias a productos | 1 a muchos | |
| productos a tamanos_producto | 1 a muchos | |
| productos y alergenos | muchos a muchos | Por producto_alergenos |
| productos e ingredientes | muchos a muchos | Por receta_items, con la cantidad |
| usuarios y productos | muchos a muchos | Por favoritos |
| usuarios a pedidos | 1 a muchos | Una clienta hace muchos pedidos |
| pastelerias a pedidos | 1 a muchos | |
| pedidos a pedido_items | 1 a muchos | |
| packs_merma a pedido_items | 1 a muchos | Un pack se vende en varios pedidos hasta agotarse |
| pedidos a pedido_estados | 1 a muchos | |
| pedidos a pagos | 1 a muchos | Puede haber un intento rechazado y uno aprobado |
| pedidos a resenas | 1 a 0 o 1 | Una reseña por pedido |
| cotizaciones a pedidos | 0 o 1 a 1 | La cotización aceptada genera un pedido |

## Triggers (archivo 04)

1. **Fecha de actualización** automática en usuarios, pastelerías, productos y pedidos.
2. **Promedio de estrellas**: al crear, cambiar, ocultar o borrar una reseña se recalcula el promedio y el total. La vista `v_pastelerias_publicas` le pone el color: rojo bajo 3, amarillo de 3 a 3,9, verde de 4 a 4,7 y ultra desde 4,8.
3. **Validar reseña**: solo la clienta del pedido, solo si se entregó, y se le quitan las etiquetas HTML.
4. **Totales del pedido**: subtotal, despacho, comisión y total, cada vez que cambian los items.
5. **Packs sorpresa**: descuenta los disponibles y no deja vender de más.
6. **Estados del pedido**: no deja revivir un pedido entregado o cancelado, fija los 15 minutos para aceptar, guarda el historial y avisa con `pg_notify`, que el microservicio de pedidos pasa a Kafka.
7. **Inventario**: descuenta ingredientes al pasar a "preparando" y avisa si algo queda bajo el mínimo.
8. **Postulaciones**: solo un admin aprueba o rechaza, y queda la fecha.
9. **Cotizaciones**: al responder vence en 48 horas; no se puede aceptar una vencida.
10. **Pagos**: revisa que el monto calce con el total, asigna boleta y deja el pedido pagado.
11. **Pastelerías**: la verificación en dos pasos se activa sola.
12. **Auditoría** de cambios sensibles (sin copiar secretos ni vectores).
13. **Nivel Merma Cero** semanal (oro, plata, bronce), que corre un job los lunes.

## Seguridad en la base

- Montos en pesos enteros: sin errores de decimales.
- Contraseñas en Firebase; códigos y respaldos solo como hash; el secreto de la app autenticadora cifrado.
- Ningún dato de tarjeta.
- Los microservicios usan consultas con parámetros (JPA en Java, SQLAlchemy en Python): nunca se pega texto de la usuaria dentro del SQL, así no hay inyección.
- Cada motor escucha solo en `127.0.0.1`, con clave, y las claves viven en `.env`, que no se sube a GitHub.
