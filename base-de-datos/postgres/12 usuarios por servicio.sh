#!/bin/bash
# =====================================================================
#  12. Crea un usuario de PostgreSQL por microservicio (hallazgo 6 de la auditoría).
#  Docker lo corre solo la primera vez que se crea la base, después de los .sql 01 a 11.
#  Las claves llegan como variables de entorno del contenedor (las pone docker-compose desde el .env).
#  En una base que ya existe lo corre infraestructura/claves/cambiar-claves.ps1.
# =====================================================================
set -euo pipefail

# Esta parte revisa que estén todas las claves antes de crear nada
for v in PG_CLAVE_USUARIOS PG_CLAVE_CATALOGO PG_CLAVE_PEDIDOS PG_CLAVE_ARCHIVOS PG_CLAVE_POSTULACIONES PG_CLAVE_REPORTES PG_CLAVE_MIGA; do
  if [ -z "${!v:-}" ]; then echo "Falta $v en el .env: corre infraestructura/claves/cambiar-claves.ps1"; exit 1; fi
done

# En esta parte crea los usuarios y les da sus permisos (roles/permisos.sql)
psql -v ON_ERROR_STOP=1 --username "${POSTGRES_USER}" --dbname "${POSTGRES_DB}" \
  -v c_usuarios="$PG_CLAVE_USUARIOS" -v c_catalogo="$PG_CLAVE_CATALOGO" -v c_pedidos="$PG_CLAVE_PEDIDOS" \
  -v c_archivos="$PG_CLAVE_ARCHIVOS" -v c_postulaciones="$PG_CLAVE_POSTULACIONES" \
  -v c_reportes="$PG_CLAVE_REPORTES" -v c_miga="$PG_CLAVE_MIGA" \
  ${PG_CLAVE_PRODUCCION:+-v c_produccion="$PG_CLAVE_PRODUCCION"} \
  -f /docker-entrypoint-initdb.d/roles/permisos.sql
# Producción (archivo 32) es opcional: si falta su clave, se agrega después con infraestructura/claves/agregar-produccion.ps1
if [ -z "${PG_CLAVE_PRODUCCION:-}" ]; then echo "Sin PG_CLAVE_PRODUCCION: el servicio Producción se agrega después con agregar-produccion.ps1"; fi
echo "Usuarios por microservicio listos."
