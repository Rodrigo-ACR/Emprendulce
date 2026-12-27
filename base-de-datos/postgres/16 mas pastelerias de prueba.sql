/* =====================================================================
   EMPRENDULCE, archivo 16: ocho pastelerías más de prueba (opcional)
   - 8 pastelerías en distintas comunas de Santiago, con 5 productos cada una,
     sus tamaños, alérgenos, horarios y algunas reseñas.
   - 5 productos para la pastelería "Suggar" si existe (la que se creó desde la web).
   Se puede correr más de una vez: lo que ya existe no se repite.
   No correr en producción.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- ---------- Dueñas y dueños de las pastelerías nuevas ----------
-- Son cuentas de prueba: no tienen cuenta en Firebase, así que no pueden iniciar sesión.
INSERT INTO usuarios (id, firebase_uid, rol, nombre, correo, telefono) VALUES
 ('00000000-0000-0000-0000-000000000108', 'demo-carmen-108',  'pasteleria', 'Carmen Soto',      'carmen@delhorno.cl',      '+56910000108'),
 ('00000000-0000-0000-0000-000000000109', 'demo-javiera-109', 'pasteleria', 'Javiera Muñoz',    'javiera@azucarmorena.cl', '+56910000109'),
 ('00000000-0000-0000-0000-000000000110', 'demo-pedro-110',   'pasteleria', 'Pedro Castillo',   'pedro@elkuchendelsur.cl', '+56910000110'),
 ('00000000-0000-0000-0000-000000000111', 'demo-fernanda-111','pasteleria', 'Fernanda Rojas',   'fernanda@petitmacaron.cl','+56910000111'),
 ('00000000-0000-0000-0000-000000000112', 'demo-ana-112',     'pasteleria', 'Ana Valenzuela',   'ana@laabuelaana.cl',      '+56910000112'),
 ('00000000-0000-0000-0000-000000000113', 'demo-diego-113',   'pasteleria', 'Diego Paredes',    'diego@cacaoymas.cl',      '+56910000113'),
 ('00000000-0000-0000-0000-000000000114', 'demo-camila-114',  'pasteleria', 'Camila Araya',     'camila@verdedulce.cl',    '+56910000114'),
 ('00000000-0000-0000-0000-000000000115', 'demo-isidora-115', 'pasteleria', 'Isidora Lagos',    'isidora@cupcakeria.cl',   '+56910000115')
ON CONFLICT (id) DO NOTHING;

-- ---------- Pastelerías (repartidas por Santiago) ----------
INSERT INTO pastelerias (id, usuario_id, nombre, slug, rut, historia, direccion, comuna, ubicacion, verificada, tema, costo_despacho) VALUES
 ('00000000-0000-0000-0000-0000000001b5', '00000000-0000-0000-0000-000000000108', 'Del Horno de Carmen', 'del-horno-de-carmen', '16234567-2',
  'Treinta años horneando para la familia y ahora para el barrio. Todo con mantequilla de verdad.',
  'Av. Concha y Toro 3120', 'Puente Alto', ST_MakePoint(-70.5760, -33.5930)::geography, TRUE, 'frutilla-crema', 2990),
 ('00000000-0000-0000-0000-0000000001b6', '00000000-0000-0000-0000-000000000109', 'Azúcar Morena', 'azucar-morena', '18456123-9',
  'Repostería con panela y azúcar rubia, menos dulce y con más sabor.',
  'Av. Vicuña Mackenna 7750', 'La Florida', ST_MakePoint(-70.5980, -33.5230)::geography, TRUE, 'chocolate-caramelo', 2490),
 ('00000000-0000-0000-0000-0000000001b7', '00000000-0000-0000-0000-000000000110', 'El Kuchen del Sur', 'el-kuchen-del-sur', '14789321-3',
  'Vine de Frutillar con las recetas de mi oma. Kuchen como en el sur, pero en Santiago.',
  'Av. Irarrázaval 2940', 'Ñuñoa', ST_MakePoint(-70.6020, -33.4540)::geography, TRUE, 'chocolate-caramelo', 3490),
 ('00000000-0000-0000-0000-0000000001b8', '00000000-0000-0000-0000-000000000111', 'Petit Macaron', 'petit-macaron', '20123456-5',
  'Estudié pastelería francesa y me enamoré de los macarons. Los hago de a poquito y con colores.',
  'Av. Providencia 1980', 'Providencia', ST_MakePoint(-70.6110, -33.4250)::geography, FALSE, 'frutilla-crema', 3990),
 ('00000000-0000-0000-0000-0000000001b9', '00000000-0000-0000-0000-000000000112', 'La Abuela Ana', 'la-abuela-ana', '17654890-8',
  'Las tortas de cumpleaños que me pedían los vecinos se volvieron un negocio. Sigo usando el horno de mi abuela.',
  'Av. Pajaritos 2150', 'Maipú', ST_MakePoint(-70.7570, -33.5100)::geography, TRUE, 'frutilla-crema', 2990),
 ('00000000-0000-0000-0000-0000000001ba', '00000000-0000-0000-0000-000000000113', 'Cacao y Más', 'cacao-y-mas', '15987234-3',
  'Chocolate de origen y mucho cariño. Brownies, trufas y tortas para los más chocolateros.',
  'Gran Avenida José Miguel Carrera 5300', 'San Miguel', ST_MakePoint(-70.6510, -33.4980)::geography, TRUE, 'chocolate-caramelo', 2490),
 ('00000000-0000-0000-0000-0000000001bb', '00000000-0000-0000-0000-000000000114', 'Verde Dulce', 'verde-dulce', '19345678-2',
  'Pastelería vegana y sin gluten: que nadie se quede sin postre por una alergia.',
  'Av. Macul 3400', 'Macul', ST_MakePoint(-70.5990, -33.4890)::geography, TRUE, 'frutilla-crema', 3490),
 ('00000000-0000-0000-0000-0000000001bc', '00000000-0000-0000-0000-000000000115', 'La Cupcakería', 'la-cupcakeria', '13456789-9',
  'Cupcakes de todos los sabores y colores, en el corazón de Santiago.',
  'Calle San Diego 820', 'Santiago', ST_MakePoint(-70.6500, -33.4560)::geography, FALSE, 'frutilla-crema', 2990)
ON CONFLICT (id) DO NOTHING;

-- Cada cuenta queda unida a su pastelería (columna del archivo 15)
UPDATE usuarios u SET pasteleria_id = p.id
FROM pastelerias p WHERE p.usuario_id = u.id AND u.id::text LIKE '00000000-0000-0000-0000-0000000001%' AND u.pasteleria_id IS NULL;

-- Horarios: de lunes a sábado
INSERT INTO horarios (pasteleria_id, dia, abre, cierra)
SELECT p.id, d, '09:00', '20:00'
FROM pastelerias p, generate_series(1, 6) d
WHERE p.id::text LIKE '00000000-0000-0000-0000-0000000001b%'
ON CONFLICT (pasteleria_id, dia) DO NOTHING;

-- ---------- Productos ----------
-- Esta parte recorre una lista y crea cada producto con sus tamaños y alérgenos.
-- Si un producto con ese nombre ya existe en esa pastelería, no lo vuelve a crear.
-- tamanos: 'nombre|porciones|precio' (porciones vacío si no aplica)
-- alergenos: 1 gluten, 2 lactosa, 3 huevo, 4 frutos secos, 5 maní, 6 soya
DO $$
DECLARE
    r RECORD;
    pa UUID;
    pr UUID;
    t TEXT;
    partes TEXT[];
BEGIN
    FOR r IN SELECT * FROM (VALUES
        -- Del Horno de Carmen
        ('del-horno-de-carmen', 'tortas',    'Torta de manjar lúcuma', 'Bizcocho de vainilla, manjar casero y crema de lúcuma.', FALSE, FALSE, TRUE,  ARRAY['15 personas|15|21990','25 personas|25|31990'], ARRAY[1,2,3]),
        ('del-horno-de-carmen', 'pasteles',  'Pie de limón',           'Masa crocante, crema de limón y merengue tostado.',     FALSE, FALSE, FALSE, ARRAY['Entero|10|11990'], ARRAY[1,2,3]),
        ('del-horno-de-carmen', 'kuchen',    'Kuchen de manzana',      'Manzanas verdes con canela sobre masa de mantequilla.', FALSE, FALSE, FALSE, ARRAY['Entero|10|10990'], ARRAY[1,2,3]),
        ('del-horno-de-carmen', 'galletas',  'Alfajores de maicena',   'Pack de 6, rellenos de manjar y coco rallado.',         FALSE, FALSE, FALSE, ARRAY['Pack de 6||4990'], ARRAY[1,2,3]),
        ('del-horno-de-carmen', 'pasteles',  'Brazo de reina',         'Bizcocho enrollado con manjar y azúcar flor.',          FALSE, FALSE, FALSE, ARRAY['Entero|8|8990'], ARRAY[1,2,3]),
        -- Azúcar Morena
        ('azucar-morena', 'tortas',    'Torta de zanahoria',        'Con nueces, canela y frosting de queso crema.',          FALSE, FALSE, TRUE,  ARRAY['12 personas|12|19990','20 personas|20|28990'], ARRAY[1,2,3,4]),
        ('azucar-morena', 'galletas',  'Galletas de panela',        'Pack de 8, crujientes por fuera y suaves por dentro.',   FALSE, FALSE, FALSE, ARRAY['Pack de 8||3990'], ARRAY[1,2,3]),
        ('azucar-morena', 'pasteles',  'Cheesecake de maracuyá',    'Base de galleta, queso crema y salsa de maracuyá.',      FALSE, FALSE, FALSE, ARRAY['Entero|10|14990'], ARRAY[1,2,3]),
        ('azucar-morena', 'cupcakes',  'Cupcakes de café',          'Pack de 6, con crema de moka.',                          FALSE, FALSE, FALSE, ARRAY['Pack de 6|6|8490'], ARRAY[1,2,3]),
        ('azucar-morena', 'kuchen',    'Kuchen de ciruela',         'Ciruelas moradas y crumble de azúcar rubia.',            FALSE, FALSE, FALSE, ARRAY['Entero|10|11490'], ARRAY[1,2,3]),
        -- El Kuchen del Sur
        ('el-kuchen-del-sur', 'kuchen',   'Kuchen de murta',         'La fruta del sur, con masa de levadura.',               FALSE, FALSE, FALSE, ARRAY['Entero|10|13990'], ARRAY[1,2,3]),
        ('el-kuchen-del-sur', 'kuchen',   'Kuchen de frambuesa',     'Frambuesas frescas y crema pastelera.',                 FALSE, FALSE, FALSE, ARRAY['Entero|10|12990'], ARRAY[1,2,3]),
        ('el-kuchen-del-sur', 'kuchen',   'Kuchen de nuez',          'Relleno de nueces y caramelo.',                         FALSE, FALSE, FALSE, ARRAY['Entero|10|13490'], ARRAY[1,2,3,4]),
        ('el-kuchen-del-sur', 'tortas',   'Torta selva negra',       'Bizcocho de chocolate, guindas y crema.',               FALSE, FALSE, TRUE,  ARRAY['15 personas|15|23990'], ARRAY[1,2,3]),
        ('el-kuchen-del-sur', 'pasteles', 'Strudel de manzana',      'Masa fina, manzana, pasas y canela.',                   FALSE, FALSE, FALSE, ARRAY['Entero|8|9990'], ARRAY[1,2]),
        -- Petit Macaron
        ('petit-macaron', 'galletas',  'Macarons surtidos',          'Caja de 12: frambuesa, pistacho, chocolate y vainilla.', FALSE, TRUE,  FALSE, ARRAY['Caja de 12||12990','Caja de 24||22990'], ARRAY[2,3,4]),
        ('petit-macaron', 'pasteles',  'Tartaleta de frutillas',     'Crema pastelera y frutillas frescas.',                   FALSE, FALSE, FALSE, ARRAY['Individual|1|3490','Entera|8|15990'], ARRAY[1,2,3]),
        ('petit-macaron', 'pasteles',  'Éclairs de chocolate',       'Pack de 4, rellenos de crema de chocolate.',             FALSE, FALSE, FALSE, ARRAY['Pack de 4||7990'], ARRAY[1,2,3]),
        ('petit-macaron', 'tortas',    'Torta ópera',                'Capas de almendra, café y ganache.',                     FALSE, FALSE, FALSE, ARRAY['10 personas|10|24990'], ARRAY[1,2,3,4]),
        ('petit-macaron', 'cupcakes',  'Mini cupcakes de vainilla',  'Pack de 12, con buttercream de colores.',                FALSE, FALSE, TRUE,  ARRAY['Pack de 12|12|9990'], ARRAY[1,2,3]),
        -- La Abuela Ana
        ('la-abuela-ana', 'tortas',    'Torta tres leches',          'Bizcocho húmedo, merengue y canela.',                    FALSE, FALSE, TRUE,  ARRAY['15 personas|15|19990','25 personas|25|29990'], ARRAY[1,2,3]),
        ('la-abuela-ana', 'tortas',    'Torta de mil hojas',         'Hojarasca crujiente y manjar.',                          FALSE, FALSE, TRUE,  ARRAY['15 personas|15|22990'], ARRAY[1,2,3]),
        ('la-abuela-ana', 'pasteles',  'Pie de manzana',             'Con masa enrejada y un toque de canela.',                FALSE, FALSE, FALSE, ARRAY['Entero|10|10990'], ARRAY[1,2,3]),
        ('la-abuela-ana', 'galletas',  'Chilenitos',                 'Pack de 6, con manjar y merengue.',                      FALSE, FALSE, FALSE, ARRAY['Pack de 6||5490'], ARRAY[1,2,3]),
        ('la-abuela-ana', 'kuchen',    'Kuchen de durazno',          'Duraznos en almíbar y crema.',                           FALSE, FALSE, FALSE, ARRAY['Entero|10|10490'], ARRAY[1,2,3]),
        -- Cacao y Más
        ('cacao-y-mas', 'tortas',    'Torta de chocolate intenso',   'Tres capas de bizcocho y ganache de 70% cacao.',         FALSE, FALSE, TRUE,  ARRAY['12 personas|12|22990','20 personas|20|32990'], ARRAY[1,2,3]),
        ('cacao-y-mas', 'galletas',  'Brownies con nueces',          'Pack de 6, húmedos y con nueces.',                       FALSE, FALSE, FALSE, ARRAY['Pack de 6||6990'], ARRAY[1,2,3,4]),
        ('cacao-y-mas', 'pasteles',  'Volcán de chocolate',          'Pack de 2, con centro líquido.',                         FALSE, FALSE, FALSE, ARRAY['Pack de 2||5990'], ARRAY[1,2,3]),
        ('cacao-y-mas', 'galletas',  'Trufas de chocolate',          'Caja de 12, bañadas en cacao.',                          FALSE, TRUE,  FALSE, ARRAY['Caja de 12||8990'], ARRAY[2]),
        ('cacao-y-mas', 'cupcakes',  'Cupcakes doble chocolate',     'Pack de 6, con chips por dentro.',                       FALSE, FALSE, FALSE, ARRAY['Pack de 6|6|8990'], ARRAY[1,2,3]),
        -- Verde Dulce (vegana y sin gluten)
        ('verde-dulce', 'veganos',    'Torta vegana de frambuesa',   'Sin leche ni huevo, con crema de coco.',                 TRUE,  FALSE, TRUE,  ARRAY['12 personas|12|23990'], ARRAY[1,6]),
        ('verde-dulce', 'sin-gluten', 'Brownie sin gluten',          'Pack de 6, con harina de almendras.',                    FALSE, TRUE,  FALSE, ARRAY['Pack de 6||7490'], ARRAY[2,3,4]),
        ('verde-dulce', 'veganos',    'Galletas veganas de avena',   'Pack de 8, endulzadas con dátiles.',                     TRUE,  FALSE, FALSE, ARRAY['Pack de 8||4490'], ARRAY[1]),
        ('verde-dulce', 'veganos',    'Cupcakes veganos de limón',   'Pack de 6, con glaseado de limón.',                      TRUE,  FALSE, FALSE, ARRAY['Pack de 6|6|8990'], ARRAY[1,6]),
        ('verde-dulce', 'sin-gluten', 'Cheesecake sin gluten',       'Base de nueces y queso crema.',                          FALSE, TRUE,  FALSE, ARRAY['Entero|10|16990'], ARRAY[2,3,4]),
        -- La Cupcakería
        ('la-cupcakeria', 'cupcakes', 'Cupcakes red velvet',         'Pack de 6, con frosting de queso crema.',                FALSE, FALSE, FALSE, ARRAY['Pack de 6|6|8990','Pack de 12|12|16990'], ARRAY[1,2,3]),
        ('la-cupcakeria', 'cupcakes', 'Cupcakes de Oreo',            'Pack de 6, con galleta molida.',                         FALSE, FALSE, FALSE, ARRAY['Pack de 6|6|8990'], ARRAY[1,2,3,6]),
        ('la-cupcakeria', 'cupcakes', 'Cupcakes de manjar',          'Pack de 6, rellenos de manjar.',                         FALSE, FALSE, TRUE,  ARRAY['Pack de 6|6|8490'], ARRAY[1,2,3]),
        ('la-cupcakeria', 'tortas',   'Torta de cupcakes',           '24 cupcakes armados como torta, con el diseño que quieras.', FALSE, FALSE, TRUE, ARRAY['24 cupcakes|24|29990'], ARRAY[1,2,3]),
        ('la-cupcakeria', 'galletas', 'Galletas decoradas',          'Pack de 6, con glasé y diseño a pedido.',                FALSE, FALSE, TRUE,  ARRAY['Pack de 6||7990'], ARRAY[1,2,3])
    ) AS v(pasteleria, categoria, nombre, descripcion, vegano, sin_gluten, personalizable, tamanos, alergenos) LOOP
        SELECT id INTO pa FROM pastelerias WHERE slug = r.pasteleria;
        CONTINUE WHEN pa IS NULL OR EXISTS (SELECT 1 FROM productos WHERE pasteleria_id = pa AND nombre = r.nombre);
        INSERT INTO productos (pasteleria_id, categoria_id, nombre, descripcion, es_vegano, sin_gluten, personalizable)
        VALUES (pa, (SELECT id FROM categorias WHERE slug = r.categoria), r.nombre, r.descripcion, r.vegano, r.sin_gluten, r.personalizable)
        RETURNING id INTO pr;
        FOREACH t IN ARRAY r.tamanos LOOP
            partes := string_to_array(t, '|');
            INSERT INTO tamanos_producto (producto_id, nombre, porciones, precio)
            VALUES (pr, partes[1], NULLIF(partes[2], '')::int, partes[3]::int);
        END LOOP;
        INSERT INTO producto_alergenos SELECT pr, a FROM unnest(r.alergenos) a;
    END LOOP;
END $$;

-- ---------- Productos para Suggar ----------
-- Busca la pastelería por su nombre (Suggar, Sugar, etc.). Si no existe, no hace nada.
DO $$
DECLARE
    pa UUID;
    r RECORD;
    pr UUID;
BEGIN
    SELECT id INTO pa FROM pastelerias
    WHERE nombre ILIKE 'sug%r%' OR slug ILIKE 'sug%r%'
    ORDER BY creado_en LIMIT 1;
    IF pa IS NULL THEN
        RAISE NOTICE 'No se encontró la pastelería Suggar: se saltan sus productos.';
        RETURN;
    END IF;
    FOR r IN SELECT * FROM (VALUES
        ('tortas',   'Torta de frutilla y crema', 'Bizcocho esponjoso, frutillas frescas y crema chantilly.', TRUE,  ARRAY['12 personas|12|20990','20 personas|20|29990'], ARRAY[1,2,3]),
        ('cupcakes', 'Cupcakes de vainilla',      'Pack de 6, con buttercream rosado.',                       FALSE, ARRAY['Pack de 6|6|7990'], ARRAY[1,2,3]),
        ('galletas', 'Galletas con chips',        'Pack de 8, con chips de chocolate.',                       FALSE, ARRAY['Pack de 8||4490'], ARRAY[1,2,3]),
        ('pasteles', 'Pie de limón',              'Crema de limón y merengue italiano.',                      FALSE, ARRAY['Entero|10|11490'], ARRAY[1,2,3]),
        ('kuchen',   'Kuchen de arándanos',       'Arándanos frescos y crumble.',                             FALSE, ARRAY['Entero|10|11990'], ARRAY[1,2,3])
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
    RAISE NOTICE 'Productos de Suggar listos.';
END $$;

-- ---------- Reseñas de las pastelerías nuevas ----------
-- Solo se reseña lo entregado, así que por cada reseña se crea un pedido entregado.
-- Las clientas son Camila y Andrea (de los datos de prueba del archivo 05).
-- Solo agrega reseñas a las pastelerías que todavía no tienen.
DO $$
DECLARE
    r RECORD;
    i INT;
    ped UUID;
    clienta UUID;
BEGIN
    FOR r IN SELECT * FROM (VALUES
        ('del-horno-de-carmen', ARRAY[5,5,4,5,5,5]),
        ('azucar-morena',       ARRAY[4,5,4,4,5]),
        ('el-kuchen-del-sur',   ARRAY[5,5,5,4,5,5,5]),
        ('petit-macaron',       ARRAY[4,4,3,5]),
        ('la-abuela-ana',       ARRAY[5,4,5,5,4]),
        ('cacao-y-mas',         ARRAY[5,5,4,5]),
        ('verde-dulce',         ARRAY[5,4,4,5,4,5]),
        ('la-cupcakeria',       ARRAY[3,4,4])
    ) AS t(slug, notas) LOOP
        CONTINUE WHEN EXISTS (SELECT 1 FROM resenas re JOIN pastelerias p ON p.id = re.pasteleria_id WHERE p.slug = r.slug);
        FOR i IN 1 .. array_length(r.notas, 1) LOOP
            clienta := CASE WHEN i % 2 = 0 THEN '00000000-0000-0000-0000-000000000003'::uuid ELSE '00000000-0000-0000-0000-000000000004'::uuid END;
            INSERT INTO pedidos (clienta_id, pasteleria_id, tipo_entrega, entrega_programada, estado)
            VALUES (clienta, (SELECT id FROM pastelerias WHERE slug = r.slug), 'retiro', now() - (i * 3 || ' days')::interval, 'entregado')
            RETURNING id INTO ped;
            INSERT INTO resenas (pedido_id, clienta_id, pasteleria_id, estrellas, texto, creado_en)
            VALUES (ped, clienta, (SELECT id FROM pastelerias WHERE slug = r.slug), r.notas[i],
                    (ARRAY['Riquísima, volvería a pedir.', 'Llegó a la hora y muy bien presentada.', 'Buena, aunque un poco dulce para mi gusto.', 'La mejor del barrio.'])[1 + (i % 4)],
                    now() - (i * 3 || ' days')::interval);
        END LOOP;
    END LOOP;
END $$;
