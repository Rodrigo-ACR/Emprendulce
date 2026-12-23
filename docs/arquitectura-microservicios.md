# Arquitectura: 16 microservicios, cada uno con su base

Regla de oro: **cada microservicio es dueño de sus datos**. Nadie lee ni escribe las tablas de otro. Si necesita algo de otro servicio, lo pide por su API (respuesta al tiro) o lo recibe por un evento de Kafka (copia local que se actualiza sola).

Todas las bases viven en **un solo PostgreSQL** (un contenedor), cada una creada con `CREATE DATABASE`. Cada microservicio tiene su propio usuario y solo puede entrar a su base.

## Los 16 y sus datos

| N.º | Microservicio | Base | Tablas propias | Estado |
|---|---|---|---|---|
| 1 | usuarios | `ed_usuarios` | usuarios (con su pastelería), direcciones, sesiones_dispositivo, codigos_respaldo | existe |
| 2 | postulaciones | `ed_postulaciones` | postulaciones | existe |
| 3 | tiendas | `ed_tiendas` | pastelerias, horarios | se separa de catalogo |
| 4 | catalogo | `ed_catalogo` | categorias, alergenos, productos, tamanos_producto, producto_alergenos, receta_items | existe |
| 5 | busqueda | `ed_busqueda` | copia de productos y pastelerías para buscar y ubicar (se llena con eventos) | se separa de catalogo |
| 6 | pedidos | `ed_pedidos` | pedidos, pedido_items, pedido_estados, cotizaciones | existe |
| 7 | inventario | `ed_inventario` | ingredientes, movimientos | con la app |
| 8 | produccion | `ed_produccion` | planes de producción | con la app |
| 9 | prediccion | `ed_prediccion` | historial y sugerencias | con la app |
| 10 | merma-cero | `ed_merma` | packs_merma | con la app (mientras, en catalogo) |
| 11 | pagos | `ed_pagos` | pagos, comisiones | se separa de pedidos |
| 12 | resenas | `ed_resenas` | resenas | se separa de catalogo y reportes |
| 13 | notificaciones | MongoDB `emprendulce` | correos enviados | existe |
| 14 | reportes | `ed_reportes` | copias de solo lectura para los informes (se llenan con eventos) | existe |
| 15 | archivos | disco (`archivos/`) | fotos y documentos | existe |
| 16 | miga | `ed_miga` + MongoDB | conocimiento (pgvector), copia del catálogo, historial | existe |

## Quién es la persona que llama (sin leer la tabla de usuarios)

Hoy cada servicio lee la tabla `usuarios` para saber el rol. Con bases separadas no puede. En su lugar:

- Al iniciar sesión, **usuarios** guarda en Redis `ed:persona:<uid>` con `{id, nombre, correo, rol, pasteleriaId}`.
- Cada servicio lo lee de Redis (junto con la marca de dos pasos), sin tocar la base de usuarios.
- Si cambia el rol (postulación aprobada), usuarios lo actualiza en Redis al tiro.

## Cómo se comunican

**Por API (respuesta al tiro)**, siempre a través de la red interna de Docker:
- pedidos le pide a catalogo el precio y la pastelería de cada producto al crear el pedido (el precio nunca viene del navegador).
- pedidos le pide a pagos que inicie y confirme el cobro.
- archivos le pregunta a catalogo y tiendas de quién es un producto o una pastelería antes de guardar una foto.

**Por eventos de Kafka (copias que se actualizan solas):**

| Tema | Lo publica | Eventos | Lo escuchan |
|---|---|---|---|
| usuarios.eventos | usuarios | USUARIO_ACTUALIZADO | reportes |
| postulaciones.eventos | postulaciones | POSTULACION_APROBADA, RECHAZADA | usuarios (cambia el rol), tiendas (crea la pastelería), notificaciones |
| tiendas.eventos | tiendas | PASTELERIA_CREADA, ACTUALIZADA | usuarios, busqueda, catalogo, reportes, miga |
| catalogo.eventos | catalogo | PRODUCTO_CREADO, ACTUALIZADO, ELIMINADO | busqueda, miga, reportes |
| pedidos.eventos | pedidos | PEDIDO_CREADO, ACEPTADO, LISTO, ENTREGADO, CANCELADO | notificaciones, reportes, inventario, resenas |
| pagos.eventos | pagos | PAGO_APROBADO, REEMBOLSADO | pedidos, notificaciones, reportes |
| resenas.eventos | resenas | RESENA_CREADA, OCULTA | tiendas y catalogo (estrellas), reportes |
| seguridad.eventos | usuarios | códigos, ingresos | notificaciones |

## Orden de trabajo (rama feature/bases-por-servicio)

1. **Persona en Redis**: ningún servicio vuelve a leer la tabla `usuarios` para saber quién llama.
2. **Una base por servicio** para los que ya están limpios: usuarios, postulaciones, archivos (sin base).
3. **tiendas** sale de catalogo.
4. **pagos** sale de pedidos; pedidos pide precios a catalogo por API.
5. **resenas** sale de catalogo y reportes.
6. **busqueda** sale de catalogo (copia por eventos).
7. **reportes** y **miga** pasan a copias por eventos.
8. Script que mueve los datos que ya tienes de la base compartida a las bases nuevas, y se borra la base compartida.

Cada paso termina con pruebas y un commit. Inventario, producción, predicción y merma-cero nacen con su base cuando se haga la app.
