/* =====================================================================
   32. Producción del día (microservicio Producción, solo para la app)
   - Esquema "produccion" con la tabla "tandas": lo que la pastelería hornea cada día,
     cuántas unidades y si ya está listo.
   - Permisos del usuario ed_produccion (si ya existe; lo crea infraestructura/claves/agregar-produccion.ps1
     o, en una instalación nueva, el archivo 12 con roles/permisos.sql).
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO produccion, catalogo, pedidos, merma, inventario, emprendulce, public;

-- ---------- 1. Esquema y tabla ----------
CREATE SCHEMA IF NOT EXISTS produccion;
REVOKE ALL ON SCHEMA produccion FROM PUBLIC;

CREATE TABLE IF NOT EXISTS produccion.tandas (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pasteleria_id  UUID NOT NULL REFERENCES catalogo.pastelerias(id) ON DELETE CASCADE,
    producto_id    UUID NOT NULL REFERENCES catalogo.productos(id) ON DELETE CASCADE,
    dia            DATE NOT NULL,                                     -- día en hora de Chile
    unidades       SMALLINT NOT NULL CHECK (unidades BETWEEN 0 AND 999),
    hecho          BOOLEAN NOT NULL DEFAULT false,                    -- ya salió del horno
    hecho_en       TIMESTAMPTZ,
    creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT tanda_unica UNIQUE (pasteleria_id, producto_id, dia)
);
CREATE INDEX IF NOT EXISTS tandas_dia_idx ON produccion.tandas (pasteleria_id, dia);
COMMENT ON TABLE produccion.tandas IS 'Producción del día de cada pastelería (app): unidades a hornear y si ya están listas';

-- Mantiene actualizado_en al día (la misma función que usan las demás tablas)
DROP TRIGGER IF EXISTS tandas_actualizado ON produccion.tandas;
CREATE TRIGGER tandas_actualizado BEFORE UPDATE ON produccion.tandas
    FOR EACH ROW EXECUTE FUNCTION emprendulce.tg_actualizado_en();

-- ---------- 2. Permisos de ed_produccion (solo si el usuario ya existe) ----------
DO $$
DECLARE columnas TEXT;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_produccion') THEN
        RAISE NOTICE 'Todavía no existe ed_produccion: los permisos se dan al crearlo';
        RETURN;
    END IF;
    GRANT USAGE ON SCHEMA produccion, merma, inventario, catalogo, pedidos, emprendulce TO ed_produccion;
    -- Lo suyo: la producción del día y los packs de Merma Cero
    GRANT SELECT, INSERT, UPDATE, DELETE ON produccion.tandas TO ed_produccion;
    GRANT SELECT, INSERT, UPDATE ON merma.packs_merma TO ed_produccion;
    -- Solo lectura: productos y precios, y los pedidos para calcular la sugerencia
    GRANT SELECT ON catalogo.productos, catalogo.tamanos_producto, catalogo.categorias TO ed_produccion;
    GRANT SELECT ON pedidos.pedidos, pedidos.pedido_items TO ed_produccion;
    -- De pastelerias, todo menos el RUT
    SELECT string_agg(quote_ident(column_name), ', ' ORDER BY ordinal_position) INTO columnas
      FROM information_schema.columns
     WHERE table_schema = 'catalogo' AND table_name = 'pastelerias' AND column_name NOT IN ('rut', 'rut_huella');
    EXECUTE format('GRANT SELECT (%s) ON catalogo.pastelerias TO ed_produccion', columnas);
    ALTER ROLE ed_produccion SET search_path = produccion, merma, inventario, catalogo, pedidos, emprendulce, public;
    ALTER ROLE ed_produccion CONNECTION LIMIT 20;
END $$;
