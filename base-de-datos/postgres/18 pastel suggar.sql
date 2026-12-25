/* =====================================================================
   EMPRENDULCE, archivo 18: Pastel Suggar (opcional, solo para pruebas)
   - Cambia el nombre de la pastelería Suggar a "Pastel Suggar" (con P mayúscula).
     Su dirección corta (slug) no cambia, así los enlaces que ya existen siguen funcionando.
   - Le agrega 7 productos chilenos: empolvados, cachitos y 5 más.
   Después de este, correr el 17 para que los productos nuevos tengan comentarios.
   Se puede correr más de una vez: lo que ya existe no se repite.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

DO $$
DECLARE
    pa UUID;
    r RECORD;
    pr UUID;
BEGIN
    -- 1. Busca la pastelería (Suggar, Sugar o Pastel Suggar). Si no existe, avisa y no hace nada.
    SELECT id INTO pa FROM pastelerias
    WHERE nombre ILIKE '%sug%r%' OR slug ILIKE '%sug%r%'
    ORDER BY creado_en LIMIT 1;
    IF pa IS NULL THEN
        RAISE NOTICE 'No se encontró la pastelería Suggar: no se cambió nada.';
        RETURN;
    END IF;

    -- 2. El nombre nuevo
    UPDATE pastelerias SET nombre = 'Pastel Suggar', actualizado_en = now() WHERE id = pa;

    -- 3. Los productos nuevos, con sus tamaños ('nombre|porciones|precio') y alérgenos
    --    (1 gluten, 2 lactosa, 3 huevo, 4 frutos secos, 5 maní, 6 soya)
    FOR r IN SELECT * FROM (VALUES
        ('pasteles', 'Empolvados',
         'Dos tapitas suaves rellenas de manjar y espolvoreadas con harina tostada, como los de la panadería del barrio.',
         FALSE, ARRAY['Pack de 6||5490', 'Pack de 12||9990'], ARRAY[1,2,3]),
        ('pasteles', 'Cachitos de crema',
         'Hojarasca crujiente en forma de cachito, rellena de crema pastelera y azúcar flor por encima.',
         FALSE, ARRAY['Pack de 6||6490'], ARRAY[1,2,3]),
        ('pasteles', 'Berlines de crema pastelera',
         'Masa frita esponjosa, rellena de crema pastelera y pasada por azúcar.',
         FALSE, ARRAY['Pack de 4||5990'], ARRAY[1,2,3]),
        ('galletas', 'Calzones rotos',
         'Crujientes, con ralladura de naranja y harta azúcar flor. Bolsa de 12.',
         FALSE, ARRAY['Bolsa de 12||3990'], ARRAY[1,3]),
        ('pasteles', 'Pan de pascua',
         'Con frutas confitadas, nueces y un toque de jengibre. El de siempre para diciembre.',
         FALSE, ARRAY['Medio kilo||6990', '1 kilo||12990'], ARRAY[1,2,3,4]),
        ('tortas', 'Torta de piña',
         'Bizcocho de vainilla, piña en almíbar y crema chantilly.',
         TRUE, ARRAY['15 personas|15|20990', '25 personas|25|30990'], ARRAY[1,2,3]),
        ('galletas', 'Alfajores bañados en chocolate',
         'Rellenos de manjar y bañados en chocolate semiamargo. Pack de 6.',
         FALSE, ARRAY['Pack de 6||6990'], ARRAY[1,2,3,6])
    ) AS v(categoria, nombre, descripcion, personalizable, tamanos, alergenos) LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM productos WHERE pasteleria_id = pa AND nombre = r.nombre);
        INSERT INTO productos (pasteleria_id, categoria_id, nombre, descripcion, personalizable)
        VALUES (pa, (SELECT id FROM categorias WHERE slug = r.categoria), r.nombre, r.descripcion, r.personalizable)
        RETURNING id INTO pr;
        INSERT INTO tamanos_producto (producto_id, nombre, porciones, precio)
        SELECT pr, (string_to_array(t, '|'))[1], NULLIF((string_to_array(t, '|'))[2], '')::int, (string_to_array(t, '|'))[3]::int
        FROM unnest(r.tamanos) t;
        INSERT INTO producto_alergenos SELECT pr, a FROM unnest(r.alergenos) a;
    END LOOP;
    RAISE NOTICE 'Pastel Suggar listo. Ahora corre el archivo 17 para los comentarios.';
END $$;
