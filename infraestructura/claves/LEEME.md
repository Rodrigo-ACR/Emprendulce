# Claves y usuarios de base de datos

`cambiar-claves.ps1` deja cada base con su propia clave y a cada microservicio con su propio usuario de PostgreSQL (hallazgo 6 de la auditoría).

## Qué hace

1. Inventa claves de 32 letras y números con el generador seguro de Windows: una para PostgreSQL (la dueña), otra para MongoDB, otra para Redis y una por microservicio.
2. En PostgreSQL aplica la migración 11 (pagos seguros) y crea los usuarios `ed_usuarios`, `ed_catalogo`, `ed_pedidos`, `ed_archivos`, `ed_postulaciones`, `ed_reportes` y `ed_miga` con `base-de-datos/postgres/roles/permisos.sql`.
3. Cambia la clave **dentro** de PostgreSQL y de MongoDB (cambiarla solo en el `.env` no basta: la base guarda la antigua).
4. Guarda todo en el `.env` (borra las `MINIO_*`, que no se usaban) y deja que solo tu usuario de Windows pueda abrirlo.
5. Reconstruye y reinicia todo con las claves nuevas.

Las claves nunca aparecen en pantalla ni en la línea de comandos: viajan por la entrada estándar de cada contenedor.

## Usar

```
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto"
powershell -ExecutionPolicy Bypass -File .\infraestructura\claves\cambiar-claves.ps1
```

Si falla a medio camino se puede volver a correr. Sirve también para rotar las claves cuando quieras.

## Qué puede hacer cada usuario

| Usuario | Lee | Escribe |
|---|---|---|
| ed_usuarios | usuarios | usuarios, dispositivos de confianza |
| ed_catalogo | catálogo, reseñas, packs | productos, tamaños, alérgenos, horarios, datos de "Mi tienda" |
| ed_pedidos | productos, pastelerías | pedidos, pagos, direcciones, historial, "tiempo para aceptar" |
| ed_archivos | productos, pastelerías, postulaciones | solo las columnas de fotos |
| ed_postulaciones | usuarios | postulaciones, pastelerías nuevas, solo el rol del usuario |
| ed_reportes | casi todo (para los informes) | solo la moderación: estado de reseñas y pastelerías |
| ed_miga | catálogo | sus documentos y la columna `embedding` |

Ninguno puede borrar tablas, cambiar la estructura, crear usuarios ni escribir en `auditoria` (los triggers de auditoría corren con permisos de la dueña). Probado: las pruebas de los 7 servicios pasan entrando con su propio usuario.


## Agregar el microservicio Producción (app de pastelerías)

`agregar-produccion.ps1` crea el usuario `ed_produccion` con una clave al azar, corre `32 produccion del dia.sql`,
guarda `PG_CLAVE_PRODUCCION` en el `.env` (sin tocar las demás claves) y levanta el servicio y el BFF:

```powershell
powershell -ExecutionPolicy Bypass -File .\infraestructura\claves\agregar-produccion.ps1
```
Desde ahora `cambiar-claves.ps1` también cambia esa clave.
