/* =====================================================================
   EMPRENDULCE, archivo 30: un esquema por microservicio
   Antes todas las tablas estaban juntas en el esquema "emprendulce". Ahora cada servicio tiene
   su propio esquema con sus tablas, sus tipos y sus vistas:

     usuarios       usuarios, direcciones, sesiones_dispositivo, codigos_respaldo
     catalogo       pastelerias, categorias, alergenos, productos, tamanos_producto, producto_alergenos,
                    horarios, dias_cerrados, favoritos, resenas, v_pastelerias_publicas
     archivos       producto_fotos, sitio_ajustes
     pedidos        pedidos, pedido_items, pedido_estados, pagos, cotizaciones, v_ganancias_diarias
     inventario     ingredientes, receta_items                (los maneja la app)
     merma          packs_merma, v_packs_vigentes             (Merma Cero, en la app)
     postulaciones  postulaciones
     miga           miga_documentos
     auditoria      auditoria                                 (solo la llenan los triggers)

   El esquema "emprendulce" queda como común: extensiones (PostGIS, pgvector, citext, pgcrypto)
   y las funciones de los triggers.

   Lectura de lo ajeno: un servicio solo puede LEER tablas de otro esquema, y de "usuarios" y
   "pastelerias" solo las columnas que no son sensibles (nunca RUT, teléfono ni el secreto de
   dos pasos). Lo revisa PostgreSQL, no el código.

   Mover una tabla de esquema no toca sus datos, llaves, índices, triggers ni permisos.
   Se puede correr más de una vez.
   ===================================================================== */

-- 1. Los esquemas (dueño: quien corre el archivo, la cuenta dueña de la base)
CREATE SCHEMA IF NOT EXISTS usuarios;
CREATE SCHEMA IF NOT EXISTS catalogo;
CREATE SCHEMA IF NOT EXISTS archivos;
CREATE SCHEMA IF NOT EXISTS pedidos;
CREATE SCHEMA IF NOT EXISTS inventario;
CREATE SCHEMA IF NOT EXISTS merma;
CREATE SCHEMA IF NOT EXISTS postulaciones;
CREATE SCHEMA IF NOT EXISTS miga;
CREATE SCHEMA IF NOT EXISTS auditoria;

-- 2. Mover tablas, vistas, tipos y secuencias sueltas (solo lo que todavía está en "emprendulce")
DO $$
DECLARE
    m RECORD;
BEGIN
    FOR m IN SELECT * FROM (VALUES
        ('usuarios','usuarios'), ('direcciones','usuarios'), ('sesiones_dispositivo','usuarios'), ('codigos_respaldo','usuarios'),
        ('pastelerias','catalogo'), ('categorias','catalogo'), ('alergenos','catalogo'), ('productos','catalogo'),
        ('tamanos_producto','catalogo'), ('producto_alergenos','catalogo'), ('horarios','catalogo'), ('dias_cerrados','catalogo'),
        ('favoritos','catalogo'), ('resenas','catalogo'),
        ('producto_fotos','archivos'), ('sitio_ajustes','archivos'),
        ('pedidos','pedidos'), ('pedido_items','pedidos'), ('pedido_estados','pedidos'), ('pagos','pedidos'), ('cotizaciones','pedidos'),
        ('ingredientes','inventario'), ('receta_items','inventario'),
        ('packs_merma','merma'),
        ('postulaciones','postulaciones'),
        ('miga_documentos','miga'),
        ('auditoria','auditoria')) AS x(tabla, esquema)
    LOOP
        IF to_regclass('emprendulce.' || m.tabla) IS NOT NULL THEN
            EXECUTE format('ALTER TABLE emprendulce.%I SET SCHEMA %I', m.tabla, m.esquema);
        END IF;
    END LOOP;

    FOR m IN SELECT * FROM (VALUES ('v_pastelerias_publicas','catalogo'), ('v_ganancias_diarias','pedidos'), ('v_packs_vigentes','merma')) AS x(vista, esquema)
    LOOP
        IF to_regclass('emprendulce.' || m.vista) IS NOT NULL THEN
            EXECUTE format('ALTER VIEW emprendulce.%I SET SCHEMA %I', m.vista, m.esquema);
        END IF;
    END LOOP;

    FOR m IN SELECT * FROM (VALUES ('boleta_numero','pedidos'), ('pedido_numero','pedidos')) AS x(sec, esquema)
    LOOP
        IF to_regclass('emprendulce.' || m.sec) IS NOT NULL THEN
            EXECUTE format('ALTER SEQUENCE emprendulce.%I SET SCHEMA %I', m.sec, m.esquema);
        END IF;
    END LOOP;

    FOR m IN SELECT * FROM (VALUES
        ('rol_usuario','usuarios'), ('metodo_dos_pasos','usuarios'),
        ('estado_pasteleria','catalogo'), ('nivel_merma','catalogo'), ('estado_resena','catalogo'), ('unidad_medida','inventario'),
        ('tipo_entrega','pedidos'), ('estado_pedido','pedidos'), ('estado_cotizacion','pedidos'), ('estado_pago','pedidos'),
        ('estado_postulacion','postulaciones')) AS x(tipo, esquema)
    LOOP
        IF EXISTS (SELECT 1 FROM pg_type t JOIN pg_namespace n ON n.oid = t.typnamespace
                   WHERE n.nspname = 'emprendulce' AND t.typname = m.tipo) THEN
            EXECUTE format('ALTER TYPE emprendulce.%I SET SCHEMA %I', m.tipo, m.esquema);
        END IF;
    END LOOP;
END $$;

-- 3. Dónde busca cada sesión las tablas cuando no se escribe el esquema (triggers, archivos SQL a mano).
--    Los nombres no se repiten entre esquemas, así que el orden no importa.
DO $$
DECLARE
    camino TEXT := 'usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, emprendulce, public';
    f RECORD;
BEGIN
    EXECUTE format('ALTER DATABASE %I SET search_path = %s', current_database(), camino);
    EXECUTE format('ALTER ROLE %I SET search_path = %s', current_user, camino);
    -- Las funciones de los triggers (y packs_cerca, miga_buscar...) siempre encuentran sus tablas
    FOR f IN SELECT p.oid::regprocedure AS firma FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
             WHERE n.nspname = 'emprendulce' AND p.prokind = 'f'
               AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = p.oid AND d.deptype = 'e')
    LOOP
        EXECUTE format('ALTER FUNCTION %s SET search_path = %s', f.firma, camino);
    END LOOP;
    -- Los usuarios de cada servicio
    FOR f IN SELECT rolname FROM pg_roles WHERE rolname IN ('ed_usuarios','ed_catalogo','ed_pedidos','ed_archivos','ed_postulaciones','ed_reportes','ed_miga')
    LOOP
        EXECUTE format('ALTER ROLE %I SET search_path = %s', f.rolname, camino);
    END LOOP;
END $$;

-- 4. Permisos de los esquemas nuevos y lectura sin datos sensibles
DO $$
DECLARE
    r TEXT;
    e TEXT;
    columnas TEXT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_usuarios') THEN
        RETURN;   -- instalación sin usuarios por servicio: no hay nada que ajustar
    END IF;
    FOREACH e IN ARRAY ARRAY['usuarios','catalogo','archivos','pedidos','inventario','merma','postulaciones','miga','auditoria'] LOOP
        EXECUTE format('REVOKE ALL ON SCHEMA %I FROM PUBLIC', e);
        FOREACH r IN ARRAY ARRAY['ed_usuarios','ed_catalogo','ed_pedidos','ed_archivos','ed_postulaciones','ed_reportes','ed_miga'] LOOP
            EXECUTE format('GRANT USAGE ON SCHEMA %I TO %I', e, r);   -- entrar al esquema; lo que puede hacer adentro va tabla por tabla
        END LOOP;
    END LOOP;

    -- usuarios.usuarios: los demás servicios leen todo MENOS rut, rut_huella, telefono y totp_secreto
    SELECT string_agg(quote_ident(column_name), ', ' ORDER BY ordinal_position) INTO columnas
      FROM information_schema.columns
     WHERE table_schema = 'usuarios' AND table_name = 'usuarios'
       AND column_name NOT IN ('rut', 'rut_huella', 'telefono', 'totp_secreto');
    FOREACH r IN ARRAY ARRAY['ed_catalogo','ed_pedidos','ed_archivos','ed_postulaciones','ed_reportes','ed_miga'] LOOP
        EXECUTE format('REVOKE SELECT ON usuarios.usuarios FROM %I', r);
        EXECUTE format('GRANT SELECT (%s) ON usuarios.usuarios TO %I', columnas, r);
    END LOOP;

    -- catalogo.pastelerias: Pedidos, Archivos, Reportes y Miga leen todo MENOS rut y rut_huella
    -- (Catálogo es la dueña y Postulaciones revisa la huella para no repetir un RUT)
    SELECT string_agg(quote_ident(column_name), ', ' ORDER BY ordinal_position) INTO columnas
      FROM information_schema.columns
     WHERE table_schema = 'catalogo' AND table_name = 'pastelerias' AND column_name NOT IN ('rut', 'rut_huella');
    FOREACH r IN ARRAY ARRAY['ed_pedidos','ed_archivos','ed_reportes','ed_miga'] LOOP
        EXECUTE format('REVOKE SELECT ON catalogo.pastelerias FROM %I', r);
        EXECUTE format('GRANT SELECT (%s) ON catalogo.pastelerias TO %I', columnas, r);
    END LOOP;
END $$;
