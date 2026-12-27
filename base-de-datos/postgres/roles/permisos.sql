/* =====================================================================
   Un usuario de PostgreSQL por microservicio, con solo los permisos que usa
   (hallazgo 6 de la auditoría).

   Antes todos entraban con la cuenta dueña de la base (que en Docker es superusuario):
   si un servicio quedaba comprometido, se abría todo. Ahora cada uno ve y cambia
   solo sus tablas, y nadie puede borrar ni cambiar la estructura.

   Lo corre "12 usuarios por servicio.sh" (al crear la base) o cambiar-claves.ps1
   (en una base que ya existe). Las claves llegan como variables de psql, nunca escritas aquí:
     psql -v c_usuarios=... -v c_catalogo=... -v c_pedidos=... -v c_archivos=...
          -v c_postulaciones=... -v c_reportes=... -v c_miga=... [-v c_produccion=...] -f permisos.sql
   c_produccion es opcional (microservicio Producción, archivo 32): si viene, también crea ed_produccion.
   Se puede correr las veces que quieras: crea lo que falta y deja las claves nuevas.
   ===================================================================== */
\set ON_ERROR_STOP on
-- Las tablas se nombran sin esquema: así sirve antes y después del archivo 30 (un esquema por servicio)
SET search_path TO usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, emprendulce, public;

-- ---------- 1. Crear los usuarios (si no existen) y ponerles su clave ----------
SELECT format('CREATE ROLE %I LOGIN', r) FROM unnest(ARRAY['ed_usuarios','ed_catalogo','ed_pedidos','ed_archivos',
       'ed_postulaciones','ed_reportes','ed_miga']) r
WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = r) \gexec

ALTER ROLE ed_usuarios      LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'c_usuarios';
ALTER ROLE ed_catalogo      LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'c_catalogo';
ALTER ROLE ed_pedidos       LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'c_pedidos';
ALTER ROLE ed_archivos      LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'c_archivos';
ALTER ROLE ed_postulaciones LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'c_postulaciones';
ALTER ROLE ed_reportes      LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'c_reportes';
ALTER ROLE ed_miga          LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'c_miga';

-- Producción (solo si llegó su clave): microservicio de la app, archivo 32
\if :{?c_produccion}
SELECT 'CREATE ROLE ed_produccion LOGIN' WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_produccion') \gexec
ALTER ROLE ed_produccion    LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD :'c_produccion';
\endif

-- ---------- 2. Partir de cero: nadie tiene nada que no se le dé abajo ----------
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
DO $$
DECLARE r TEXT;
        e TEXT;
BEGIN
  -- (ed_produccion no está aquí: sus permisos los maneja entero el archivo 32)
  FOREACH r IN ARRAY ARRAY['ed_usuarios','ed_catalogo','ed_pedidos','ed_archivos','ed_postulaciones','ed_reportes','ed_miga'] LOOP
    -- En cada esquema que exista (el común y, desde el archivo 30, uno por servicio)
    FOREACH e IN ARRAY ARRAY['emprendulce','usuarios','catalogo','archivos','pedidos','inventario','merma','postulaciones','miga','auditoria'] LOOP
      IF EXISTS (SELECT 1 FROM pg_namespace WHERE nspname = e) THEN
        EXECUTE format('REVOKE ALL ON SCHEMA %I FROM PUBLIC', e);
        EXECUTE format('REVOKE ALL ON ALL TABLES IN SCHEMA %I FROM %I', e, r);
        EXECUTE format('REVOKE ALL ON ALL SEQUENCES IN SCHEMA %I FROM %I', e, r);
        EXECUTE format('GRANT USAGE ON SCHEMA %I TO %I', e, r);
      END IF;
    END LOOP;
    -- Los triggers nombran las tablas sin esquema: cada usuario las busca en todos
    EXECUTE format('ALTER ROLE %I SET search_path = usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, emprendulce, public', r);
    -- Cada uno solo puede abrir pocas conexiones (frena a un servicio que se descontrola)
    EXECUTE format('ALTER ROLE %I CONNECTION LIMIT 20', r);
  END LOOP;
END $$;

-- ---------- 3. Los triggers de auditoría y de estrellas corren con permisos de la dueña ----------
-- Así ningún servicio puede escribir directo en "auditoria" (no puede inventar ni borrar registros),
-- pero sus cambios igual quedan anotados.
ALTER FUNCTION tg_auditar()             SECURITY DEFINER SET search_path = usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, emprendulce, public;
ALTER FUNCTION tg_recalcular_estrellas() SECURITY DEFINER SET search_path = usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, emprendulce, public;
REVOKE ALL ON FUNCTION tg_auditar(), tg_recalcular_estrellas() FROM PUBLIC;

-- ---------- 4. Usuarios: cuentas y dispositivos de confianza ----------
GRANT SELECT, INSERT, UPDATE ON usuarios TO ed_usuarios;
GRANT SELECT, INSERT, UPDATE ON direcciones TO ed_usuarios;   -- "Mis datos": sus direcciones (borrar = esconder)
GRANT SELECT, INSERT, UPDATE, DELETE ON sesiones_dispositivo, codigos_respaldo TO ed_usuarios;
GRANT USAGE ON SEQUENCE codigos_respaldo_id_seq TO ed_usuarios;

-- ---------- 5. Catálogo: productos, tamaños, alérgenos, horarios y "Mi tienda" ----------
GRANT SELECT ON usuarios, categorias, alergenos, resenas, packs_merma, pastelerias, favoritos TO ed_catalogo;
GRANT SELECT ON v_packs_vigentes TO ed_catalogo;
GRANT SELECT, INSERT, UPDATE ON productos TO ed_catalogo;
GRANT SELECT, INSERT, UPDATE, DELETE ON tamanos_producto, producto_alergenos, horarios TO ed_catalogo;
GRANT UPDATE (historia, tema, radio_despacho_km, costo_despacho, actualizado_en) ON pastelerias TO ed_catalogo;
GRANT EXECUTE ON FUNCTION packs_cerca(DOUBLE PRECISION, DOUBLE PRECISION, NUMERIC) TO ed_catalogo;
GRANT USAGE ON SEQUENCE horarios_id_seq TO ed_catalogo;

-- ---------- 6. Pedidos: pedidos, pagos, direcciones ----------
GRANT SELECT ON usuarios, productos, tamanos_producto, pastelerias, resenas, receta_items, cotizaciones, horarios TO ed_pedidos;   -- horarios: no acepta pedidos fuera del horario de la pastelería
GRANT SELECT, INSERT, UPDATE ON pedidos, pedido_items, pagos TO ed_pedidos;
GRANT SELECT, INSERT, UPDATE, DELETE ON direcciones TO ed_pedidos;
GRANT SELECT, INSERT ON pedido_estados TO ed_pedidos;                          -- historial (lo llena un trigger)
GRANT SELECT, UPDATE ON packs_merma, ingredientes TO ed_pedidos;               -- reservar packs y descontar inventario (triggers)
GRANT UPDATE (minutos_aceptar, actualizado_en) ON pastelerias TO ed_pedidos;   -- "tiempo para aceptar"
GRANT USAGE ON SEQUENCE boleta_numero, pedido_numero, pedido_estados_id_seq TO ed_pedidos;   -- boleta, número del pedido e historial

-- ---------- 7. Archivos: fotos de productos y pastelerías ----------
GRANT SELECT ON usuarios, productos, pastelerias, postulaciones TO ed_archivos;
GRANT UPDATE (foto, actualizado_en) ON productos TO ed_archivos;
GRANT UPDATE (foto_chef, foto_local, actualizado_en) ON pastelerias TO ed_archivos;

-- ---------- 8. Postulaciones: postular y aprobar (crea la pastelería) ----------
-- El rol ya no lo cambia Postulaciones: lo cambia Usuarios al recibir el evento POSTULACION_APROBADA
GRANT SELECT ON usuarios TO ed_postulaciones;
GRANT SELECT, INSERT, UPDATE ON postulaciones TO ed_postulaciones;
GRANT SELECT, INSERT ON pastelerias TO ed_postulaciones;
GRANT USAGE ON SEQUENCE postulaciones_numero_seq TO ed_postulaciones;

-- ---------- 9. Reportes: solo lectura, más la moderación del admin ----------
GRANT SELECT ON pedidos, pedido_items, pedido_estados, pagos, pastelerias, productos, categorias, usuarios,
                postulaciones, resenas, packs_merma TO ed_reportes;
GRANT UPDATE (estado, motivo_reporte, reportada_por, reportada_en, revisada_por) ON resenas TO ed_reportes;
GRANT UPDATE (verificada, estado, actualizado_en) ON pastelerias TO ed_reportes;

-- ---------- 10. Miga: lee el catálogo y maneja sus documentos ----------
GRANT SELECT ON usuarios, pastelerias, productos, tamanos_producto, categorias, horarios TO ed_miga;
GRANT SELECT, INSERT, UPDATE, DELETE ON miga_documentos TO ed_miga;
GRANT UPDATE (embedding) ON productos TO ed_miga;
GRANT EXECUTE ON FUNCTION miga_buscar(VECTOR, UUID, INT) TO ed_miga;

-- ---------- Tablas y columnas de archivos posteriores (21 en adelante) ----------
-- En una instalación nueva este archivo corre antes que ellos (lo llama el archivo 12), así que aquí solo se
-- dan si ya existen; cada archivo nuevo además da sus propios permisos al crearse.
DO $$
BEGIN
    IF to_regclass('producto_fotos') IS NOT NULL THEN
        GRANT SELECT ON producto_fotos TO ed_catalogo;                          -- galería de cada producto (archivo 21)
        GRANT SELECT, INSERT, UPDATE, DELETE ON producto_fotos TO ed_archivos;  -- las fotos de más de cada producto
    END IF;
    IF to_regclass('dias_cerrados') IS NOT NULL THEN            -- archivo 23
        GRANT UPDATE (instagram, whatsapp, pausada, mensaje_pausa) ON pastelerias TO ed_catalogo;
        GRANT SELECT, INSERT, DELETE ON dias_cerrados TO ed_catalogo;
        GRANT SELECT ON dias_cerrados TO ed_pedidos;    -- no acepta pedidos los días cerrados
        GRANT SELECT ON dias_cerrados TO ed_miga;
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'resenas' AND column_name = 'respondida_en') THEN   -- archivo 24
        GRANT UPDATE (respuesta, respondida_en) ON resenas TO ed_catalogo;   -- la pastelería responde sus reseñas
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'pedidos' AND column_name = 'motivo_rechazo') THEN    -- archivo 26
        GRANT INSERT ON resenas TO ed_pedidos;   -- la clienta opina de su pedido entregado
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'pastelerias' AND column_name = 'rut_huella') THEN      -- archivo 27
        GRANT UPDATE (rut, rut_huella) ON pastelerias TO ed_postulaciones;   -- cifra el RUT de las pastelerías antiguas
    END IF;
    IF to_regclass('sitio_ajustes') IS NOT NULL THEN                                                     -- archivo 28
        GRANT INSERT, DELETE ON favoritos TO ed_catalogo;
        GRANT SELECT, INSERT, UPDATE ON sitio_ajustes TO ed_archivos;
    END IF;
END $$;

-- ---------- 11. Producción (archivo 32) ----------
-- Aquí solo se crea ed_produccion y se le pone su clave (arriba). Sus permisos los da el archivo 32,
-- que también sirve para agregar el servicio a una base que ya existe.

-- ---------- Desde el archivo 30: leer lo ajeno sin datos sensibles ----------
-- De usuarios y pastelerias, los demás servicios solo pueden leer las columnas que no son sensibles.
DO $$
DECLARE
    r TEXT;
    columnas TEXT;
BEGIN
    IF to_regclass('usuarios.usuarios') IS NULL THEN RETURN; END IF;   -- todavía sin esquemas por servicio
    SELECT string_agg(quote_ident(column_name), ', ' ORDER BY ordinal_position) INTO columnas
      FROM information_schema.columns
     WHERE table_schema = 'usuarios' AND table_name = 'usuarios' AND column_name NOT IN ('rut', 'rut_huella', 'telefono', 'totp_secreto');
    FOREACH r IN ARRAY ARRAY['ed_catalogo','ed_pedidos','ed_archivos','ed_postulaciones','ed_reportes','ed_miga'] LOOP
        EXECUTE format('REVOKE SELECT ON usuarios.usuarios FROM %I', r);
        EXECUTE format('GRANT SELECT (%s) ON usuarios.usuarios TO %I', columnas, r);
    END LOOP;
    SELECT string_agg(quote_ident(column_name), ', ' ORDER BY ordinal_position) INTO columnas
      FROM information_schema.columns
     WHERE table_schema = 'catalogo' AND table_name = 'pastelerias' AND column_name NOT IN ('rut', 'rut_huella');
    FOREACH r IN ARRAY ARRAY['ed_pedidos','ed_archivos','ed_reportes','ed_miga'] LOOP
        EXECUTE format('REVOKE SELECT ON catalogo.pastelerias FROM %I', r);
        EXECUTE format('GRANT SELECT (%s) ON catalogo.pastelerias TO %I', columnas, r);
    END LOOP;
END $$;
