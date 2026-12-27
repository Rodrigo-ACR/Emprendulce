# Emprendulce, base de datos

Todo es gratis: PostgreSQL, PostGIS, pgvector, MongoDB Community, Redis y Kafka son de código abierto, y Docker Desktop es gratis para estudiantes y uso personal.

## Qué hay en esta carpeta

| Archivo | Qué es |
|---|---|
| `Entidades y relaciones.md` | Cada entidad explicada, con sus relaciones y por qué está en cada motor |
| `diagrama/modelo entidad relacion.png` y `.svg` | El modelo entidad relación (24 tablas, 37 relaciones), por colores según el microservicio |
| `diagrama/modelo entidad relacion.mmd` | El mismo diagrama en Mermaid, para editarlo en mermaid.live |
| `postgres/01 extensiones y tipos.sql` | Extensiones (PostGIS, pgvector, pgcrypto, citext) y tipos |
| `postgres/02 tablas.sql` | Los CREATE TABLE con sus reglas (CHECK, UNIQUE, llaves) |
| `postgres/03 indices y vistas.sql` | Índices, vistas y funciones (packs cerca, búsqueda de Miga) |
| `postgres/04 triggers.sql` | Los 13 triggers y funciones automáticas |
| `postgres/05 datos de prueba.sql` | Camila, Doña Rosa y el admin, para probar |
| `postgres/06 pruebas de triggers.sql` | Prueba un pedido completo y deshace todo al final |
| `postgres/07` a `10` | Más datos de prueba, tiempo para aceptar, postulaciones completas y reseñas reportadas |
| `postgres/11 pagos seguros.sql` | Un solo pago aprobado por pedido, estados `por_confirmar` y `reembolso_pendiente` (auditoría 1 y 2) |
| `postgres/12 usuarios por servicio.sh` | Crea un usuario de PostgreSQL por microservicio al crear la base (auditoría 6) |
| `postgres/13` a `29` | Cambios y datos que se fueron agregando (fotos, favoritos, cifrado, reseñas, etc.) |
| `postgres/30 esquemas por servicio.sql` | Separa las tablas en un esquema por microservicio (ver abajo) |
| `postgres/31 mas resenas reportadas.sql` | Datos de prueba para la moderación de reseñas |
| `postgres/32 produccion del dia.sql` | Esquema `produccion` (producción del día de la app) y permisos de `ed_produccion` |
| `postgres/33 inventario en la app.sql` | Permisos de `ed_produccion` sobre el inventario e insumos de prueba para la app |
| `postgres/34 aviso antes de vencer.sql` | Columna para avisar una sola vez a la pastelería que un pedido está por vencer |
| `postgres/roles/permisos.sql` | Qué puede leer y escribir cada microservicio (lo usan el `.sh` y `cambiar-claves.ps1`) |
| `mongodb/01 colecciones.js` | Colecciones con validador: Miga, notificaciones, correos, seguridad, merma |
| `mongodb/03 avisos al celular.js` | Colección `dispositivos_push` y tipos nuevos de avisos en `notificaciones` |
| `redis/claves de redis.md` | Todas las claves, cuánto duran y el flujo de la verificación en dos pasos |

## Un esquema por microservicio

Desde el archivo 30 hay una sola base PostgreSQL, pero cada microservicio tiene su propio esquema:

| Esquema | Tablas | Dueño |
|---|---|---|
| `usuarios` | usuarios, direcciones, sesiones_dispositivo, codigos_respaldo | Usuarios (direcciones las escribe Pedidos) |
| `catalogo` | pastelerias, productos, categorias, alergenos, tamanos_producto, producto_alergenos, horarios, dias_cerrados, favoritos, resenas | Catálogo |
| `archivos` | producto_fotos, sitio_ajustes | Archivos |
| `pedidos` | pedidos, pedido_items, pedido_estados, pagos, cotizaciones | Pedidos |
| `inventario` | ingredientes, receta_items | App (Producción) |
| `merma` | packs_merma | Producción (Merma Cero, app) |
| `postulaciones` | postulaciones | Postulaciones |
| `miga` | miga_documentos | Miga |
| `auditoria` | auditoria | Solo los triggers |
| `produccion` | tandas | Producción (app) |

El esquema `emprendulce` quedó para lo común (extensiones y funciones de los triggers). Cada servicio escribe en su esquema y solo lee lo que necesita de los otros. Ningún otro servicio puede leer `rut`, `rut_huella`, `telefono` ni `totp_secreto` de `usuarios.usuarios`, ni `rut` ni `rut_huella` de `catalogo.pastelerias` (Postulaciones sí, porque revisa que el RUT no se repita).

Los archivos de PostgreSQL ya se probaron en un PostgreSQL 16 con PostGIS y pgvector: corren sin errores y las 13 pruebas del archivo 06 pasan. También se probó crear todo desde cero, del 01 al 30.

## Camino recomendado: Docker (todo en 3 pasos)

En Windows es lo más fácil, porque pgvector no trae instalador para Windows y Redis no tiene versión oficial para Windows.

1. Instala Docker Desktop: https://docs.docker.com/desktop/setup/install/windows-install/
   (te pide activar WSL 2; acepta y reinicia).
2. En esta carpeta, copia `.env.ejemplo` como `.env` y cambia las tres claves.
3. Abre una terminal aquí y escribe:

```
docker compose up -d
```

La primera vez arma la imagen de PostgreSQL con PostGIS y pgvector, crea las tablas, los triggers, los datos de prueba y las colecciones de MongoDB. Para revisar que quedó:

```
docker compose ps
docker exec -it ed-postgres psql -U emprendulce -d emprendulce -c "select nombre, promedio_estrellas from catalogo.pastelerias;"
```

Conexiones para los microservicios (desde tu PC):

| Motor | Dirección |
|---|---|
| PostgreSQL | `localhost:5433`, base `emprendulce` (dentro de Docker: `postgres:5432`) |
| MongoDB | `mongodb://emprendulce:<clave>@localhost:27017/emprendulce?authSource=admin` |
| Redis | `localhost:6379` con la clave del `.env` |
| Kafka | `localhost:9092` (entre contenedores: `kafka:29092`) |

## Camino manual: instalar cada uno en Windows

### PostgreSQL
- Descarga oficial: https://www.postgresql.org/download/windows/
- Instalador de EDB (el que recomienda la página oficial): https://www.enterprisedb.com/downloads/postgres-postgresql-downloads
- Usa la versión 17. Al terminar, el instalador ofrece abrir **Stack Builder**.

### PostGIS
- En Stack Builder: Spatial Extensions, PostGIS.
- Si no aparece para tu versión, descárgalo aparte: https://postgis.net/windows_downloads/
- Después, en tu base: `CREATE EXTENSION postgis;` (el archivo 01 ya lo hace).

### pgvector
- Proyecto oficial: https://github.com/pgvector/pgvector
- En Windows no hay instalador: hay que compilarlo con Visual Studio (C++) usando `nmake /F Makefile.win`, siguiendo la sección Windows del README. Por eso conviene Docker, donde viene listo.

### MongoDB Community Server
- Descarga: https://www.mongodb.com/try/download/community
- Guía de instalación: https://www.mongodb.com/docs/manual/administration/install-community/
- Para ver los datos: MongoDB Compass (viene en el mismo instalador) y mongosh: https://www.mongodb.com/try/download/shell
- Crear las colecciones: `mongosh "mongodb://localhost:27017/emprendulce" "mongodb/01 colecciones.js"`

### Redis
Redis no tiene versión oficial para Windows. Opciones:
- WSL 2 (Ubuntu dentro de Windows): https://redis.io/docs/latest/operate/oss_and_stack/install/archive/install-redis/install-redis-on-windows/
- Memurai, compatible con Redis, tiene edición gratis para desarrollo: https://www.memurai.com/get-memurai
- Docker (lo que usa el `docker-compose.yml`).

### Kafka (modo KRaft, sin Zookeeper)
- Imagen oficial de Docker: https://hub.docker.com/r/apache/kafka
- Prueba rápida: `docker run -p 9092:9092 apache/kafka:latest`
- Descarga sin Docker: https://kafka.apache.org/downloads

### Para ver y editar todo
- DBeaver Community (PostgreSQL, y MongoDB con extensión): https://dbeaver.io/download/
- pgAdmin (viene con el instalador de PostgreSQL): https://www.pgadmin.org/download/

## Correr los SQL a mano (sin Docker)

En orden, en una base llamada `emprendulce`:

```
psql -U postgres -d emprendulce -f "postgres/01 extensiones y tipos.sql"
psql -U postgres -d emprendulce -f "postgres/02 tablas.sql"
psql -U postgres -d emprendulce -f "postgres/03 indices y vistas.sql"
psql -U postgres -d emprendulce -f "postgres/04 triggers.sql"
psql -U postgres -d emprendulce -f "postgres/05 datos de prueba.sql"
psql -U postgres -d emprendulce -f "postgres/06 pruebas de triggers.sql"
```

Si el último termina con `TODAS LAS PRUEBAS PASARON`, está todo bien.
