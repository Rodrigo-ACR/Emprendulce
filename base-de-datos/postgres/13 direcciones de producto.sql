/* =====================================================================
   13. Direcciones de producto legibles, sin id
   Antes:  /producto/00000000-0000-0000-0000-0000000000c3
   Ahora:  /p/dona-rosa/galletas-de-avena
   - slug_de(texto): "Torta Tres Leches (15 p.)" -> "torta-tres-leches-15-p"
   - productos.slug: se arma solo (trigger) al crear o renombrar, único dentro de la pastelería
     ("torta-de-chocolate", "torta-de-chocolate-2"...). Un producto borrado libera su nombre.
   Se puede correr sobre una base que ya existe: no borra nada.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)
SET client_min_messages = warning;

-- Convierte un texto en nombre corto: minúsculas, sin tildes, solo letras, números y guiones
CREATE OR REPLACE FUNCTION slug_de(texto TEXT) RETURNS TEXT LANGUAGE sql IMMUTABLE AS $$
    SELECT coalesce(nullif(left(trim(BOTH '-' FROM regexp_replace(
               translate(lower(coalesce(texto, '')), 'áéíóúüñàèìòùâêîôûäëïö', 'aeiouunaeiouaeiouaeio'),
               '[^a-z0-9]+', '-', 'g')), 80), ''), 'producto')
$$;

ALTER TABLE productos ADD COLUMN IF NOT EXISTS slug VARCHAR(90);

-- Pone el slug al crear o renombrar; si ya existe en la misma pastelería le agrega -2, -3...
CREATE OR REPLACE FUNCTION tg_slug_producto() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    base TEXT := slug_de(NEW.nombre);
    candidato TEXT := base;
    n INT := 2;
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.nombre IS NOT DISTINCT FROM OLD.nombre AND NEW.slug IS NOT NULL THEN
        RETURN NEW;   -- no cambió el nombre: se queda con su dirección
    END IF;
    WHILE EXISTS (SELECT 1 FROM productos
                  WHERE pasteleria_id = NEW.pasteleria_id AND slug = candidato
                    AND eliminado_en IS NULL AND id IS DISTINCT FROM NEW.id) LOOP
        candidato := base || '-' || n;
        n := n + 1;
    END LOOP;
    NEW.slug := candidato;
    RETURN NEW;
END $$;

DROP TRIGGER IF EXISTS productos_slug ON productos;
CREATE TRIGGER productos_slug BEFORE INSERT OR UPDATE OF nombre, slug ON productos
FOR EACH ROW EXECUTE FUNCTION tg_slug_producto();

-- Los productos que ya existen reciben su slug (en orden de creación: el más antiguo se queda sin número)
DO $$
DECLARE r RECORD;
BEGIN
    FOR r IN SELECT id FROM productos WHERE slug IS NULL ORDER BY creado_en, id LOOP
        UPDATE productos SET slug = NULL WHERE id = r.id;   -- el trigger lo calcula
    END LOOP;
END $$;

-- Dos productos activos de la misma pastelería nunca tienen el mismo slug
CREATE UNIQUE INDEX IF NOT EXISTS productos_slug_unico ON productos (pasteleria_id, slug) WHERE eliminado_en IS NULL;
