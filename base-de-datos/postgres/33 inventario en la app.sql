/* =====================================================================
   33. Inventario en la app (microservicio Producción)
   - Permisos de ed_produccion sobre inventario.ingredientes y inventario.receta_items
     (si el usuario ya existe; si no, se dan al crearlo con el archivo 32).
   - Insumos de prueba para Doña Rosa y Pastel Suggar, con algunos "por acabarse"
     y recetas simples, para ver el aviso de la app.
   Se puede correr más de una vez: lo que ya existe no se repite.
   ===================================================================== */
SET search_path TO inventario, catalogo, usuarios, emprendulce, public;

-- ---------- 1. Permisos ----------
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_produccion') THEN
        RAISE NOTICE 'Todavía no existe ed_produccion: corre este archivo otra vez después de crearlo';
        RETURN;
    END IF;
    GRANT USAGE ON SCHEMA inventario TO ed_produccion;
    -- Los insumos y las recetas los maneja la app (agregar, editar, ajustar stock y borrar)
    GRANT SELECT, INSERT, UPDATE, DELETE ON inventario.ingredientes, inventario.receta_items TO ed_produccion;
END $$;

-- ---------- 2. Insumos de prueba ----------
DO $$
DECLARE
    pa UUID;
    r RECORD;
BEGIN
    -- Doña Rosa y Pastel Suggar (la que exista)
    FOR pa IN SELECT id FROM catalogo.pastelerias WHERE nombre ILIKE '%doña rosa%' OR nombre ILIKE '%sug%r%' LOOP
        -- nombre, unidad, stock, mínimo, costo por unidad
        FOR r IN SELECT * FROM (VALUES
            ('Huevos',            'unidad', 12,  30,  180),
            ('Harina',            'kg',     12,   5, 1200),
            ('Manjar',            'kg',     0.5,  3, 4200),
            ('Harina sin gluten', 'kg',     3,    4, 3900),
            ('Leche condensada',  'unidad', 14,   6, 1890),
            ('Azúcar',            'kg',     9,    4,  990),
            ('Mantequilla',       'kg',     4,    2, 8900),
            ('Crema',             'l',      5,    3, 3500),
            ('Chocolate',         'kg',     2,    1, 9800)
        ) AS v(nombre, unidad, stock, minimo, costo) LOOP
            INSERT INTO inventario.ingredientes (pasteleria_id, nombre, unidad, stock, stock_minimo, costo_unidad)
            VALUES (pa, r.nombre, r.unidad::unidad_medida, r.stock, r.minimo, r.costo)
            ON CONFLICT (pasteleria_id, nombre) DO NOTHING;
        END LOOP;

        -- Recetas simples: por cada producto de la pastelería que no tenga receta, huevos, harina y azúcar
        INSERT INTO inventario.receta_items (producto_id, ingrediente_id, cantidad)
        SELECT pr.id, i.id, CASE i.nombre WHEN 'Huevos' THEN 4 WHEN 'Harina' THEN 0.5 ELSE 0.3 END
          FROM catalogo.productos pr
          JOIN inventario.ingredientes i ON i.pasteleria_id = pa AND i.nombre IN ('Huevos', 'Harina', 'Azúcar')
         WHERE pr.pasteleria_id = pa AND pr.eliminado_en IS NULL
           AND NOT EXISTS (SELECT 1 FROM inventario.receta_items x WHERE x.producto_id = pr.id)
        ON CONFLICT DO NOTHING;
    END LOOP;
END $$;
