/* =====================================================================
   EMPRENDULCE, archivo 07: más datos de prueba (opcional)
   Tres pastelerías más, sus productos y reseñas, para que la web
   tenga qué mostrar. Correr después del 05. No correr en producción.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

-- ---------- Dueñas de las pastelerías nuevas ----------
-- (el trigger les activa la verificación en dos pasos)
INSERT INTO usuarios (id, firebase_uid, rol, nombre, correo, telefono) VALUES
 ('00000000-0000-0000-0000-000000000005', 'fb-lila-005',  'pasteleria', 'Lila Fuentes',   'lila@lilavegana.cl',  '+56955555555'),
 ('00000000-0000-0000-0000-000000000006', 'fb-tomas-006', 'pasteleria', 'Tomás Herrera',  'tomas@lamigafeliz.cl', '+56966666666'),
 ('00000000-0000-0000-0000-000000000007', 'fb-sofi-007',  'pasteleria', 'Sofía Reyes',    'sofia@dulcenube.cl',   '+56977777777');

-- ---------- Pastelerías (cerca de Puente Alto) ----------
INSERT INTO pastelerias (id, usuario_id, nombre, slug, rut, historia, direccion, comuna, ubicacion, verificada, tema, costo_despacho) VALUES
 ('00000000-0000-0000-0000-0000000000b2', '00000000-0000-0000-0000-000000000005', 'Lila Vegana', 'lila-vegana', '15678234-1',
  'Partí haciendo tortas veganas para mi hermana, que es alérgica a la leche. Hoy todo lo que horneo es sin productos animales.',
  'Av. Gabriela 2350', 'Puente Alto', ST_MakePoint(-70.5650, -33.6000)::geography, TRUE, 'macaron', 3490),
 ('00000000-0000-0000-0000-0000000000b3', '00000000-0000-0000-0000-000000000006', 'La Miga Feliz', 'la-miga-feliz', '17345890-2',
  'Con mi pareja abrimos este rincón en 2019. Nuestras galletas de avena se acaban antes del mediodía.',
  'Calle Eyzaguirre 845', 'Puente Alto', ST_MakePoint(-70.5880, -33.6150)::geography, TRUE, 'chocolate-caramelo', 2490),
 ('00000000-0000-0000-0000-0000000000b4', '00000000-0000-0000-0000-000000000007', 'Dulce Nube', 'dulce-nube', '19876543-3',
  'Somos nuevas en el barrio: cupcakes y tortas de colores para cumpleaños.',
  'Av. Ejército Libertador 1200', 'La Florida', ST_MakePoint(-70.5950, -33.5600)::geography, FALSE, 'frutilla-crema', 3990);

INSERT INTO horarios (pasteleria_id, dia, abre, cierra)
SELECT p, d, '09:30', '20:30' FROM unnest(ARRAY['00000000-0000-0000-0000-0000000000b2','00000000-0000-0000-0000-0000000000b3','00000000-0000-0000-0000-0000000000b4']::uuid[]) p, generate_series(1, 6) d;

-- ---------- Más productos para Doña Rosa ----------
INSERT INTO productos (id, pasteleria_id, categoria_id, nombre, descripcion, personalizable, sin_gluten) VALUES
 ('00000000-0000-0000-0000-0000000000c4', '00000000-0000-0000-0000-0000000000b1', 1, 'Torta de mil hojas', 'Manjar casero y hojarasca crujiente.', TRUE, FALSE),
 ('00000000-0000-0000-0000-0000000000c5', '00000000-0000-0000-0000-0000000000b1', 5, 'Kuchen de nuez', 'Receta del sur, con nueces de Curacaví.', FALSE, FALSE),
 ('00000000-0000-0000-0000-0000000000c6', '00000000-0000-0000-0000-0000000000b1', 2, 'Brazo de reina', 'Bizcocho enrollado con manjar.', FALSE, FALSE);

-- ---------- Productos de las pastelerías nuevas ----------
INSERT INTO productos (id, pasteleria_id, categoria_id, nombre, descripcion, es_vegano, sin_gluten, personalizable) VALUES
 ('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-0000000000b2', 3, 'Cupcakes veganos de vainilla', 'Pack de 6, con crema de coco.', TRUE, FALSE, FALSE),
 ('00000000-0000-0000-0000-0000000000d2', '00000000-0000-0000-0000-0000000000b2', 1, 'Torta vegana de chocolate', 'Sin leche ni huevo, igual de húmeda.', TRUE, FALSE, TRUE),
 ('00000000-0000-0000-0000-0000000000d3', '00000000-0000-0000-0000-0000000000b2', 4, 'Galletas de avena sin gluten', 'Pack de 8, endulzadas con dátiles.', TRUE, TRUE, FALSE),
 ('00000000-0000-0000-0000-0000000000d4', '00000000-0000-0000-0000-0000000000b3', 4, 'Galletas de avena y chips', 'Pack de 6, recién horneadas.', FALSE, FALSE, FALSE),
 ('00000000-0000-0000-0000-0000000000d5', '00000000-0000-0000-0000-0000000000b3', 2, 'Pie de maracuyá', 'Base de galleta y mousse de maracuyá.', FALSE, FALSE, FALSE),
 ('00000000-0000-0000-0000-0000000000d6', '00000000-0000-0000-0000-0000000000b3', 5, 'Kuchen de frambuesa', 'Con frambuesas del sur.', FALSE, FALSE, FALSE),
 ('00000000-0000-0000-0000-0000000000d7', '00000000-0000-0000-0000-0000000000b4', 3, 'Cupcakes arcoíris', 'Pack de 6, ideales para cumpleaños.', FALSE, FALSE, TRUE),
 ('00000000-0000-0000-0000-0000000000d8', '00000000-0000-0000-0000-0000000000b4', 1, 'Torta unicornio', 'Tres pisos de colores, decoración a pedido.', FALSE, FALSE, TRUE);

INSERT INTO tamanos_producto (producto_id, nombre, porciones, precio) VALUES
 ('00000000-0000-0000-0000-0000000000c4', '15 personas', 15, 22990), ('00000000-0000-0000-0000-0000000000c4', '25 personas', 25, 32990),
 ('00000000-0000-0000-0000-0000000000c5', 'Entero', 10, 13990),
 ('00000000-0000-0000-0000-0000000000c6', 'Entero', 8, 9990),
 ('00000000-0000-0000-0000-0000000000d1', 'Pack de 6', 6, 8990),
 ('00000000-0000-0000-0000-0000000000d2', '12 personas', 12, 21990), ('00000000-0000-0000-0000-0000000000d2', '20 personas', 20, 30990),
 ('00000000-0000-0000-0000-0000000000d3', 'Pack de 8', NULL, 4990),
 ('00000000-0000-0000-0000-0000000000d4', 'Pack de 6', NULL, 3500),
 ('00000000-0000-0000-0000-0000000000d5', 'Entero', 10, 11990),
 ('00000000-0000-0000-0000-0000000000d6', 'Entero', 10, 12990),
 ('00000000-0000-0000-0000-0000000000d7', 'Pack de 6', 6, 9990),
 ('00000000-0000-0000-0000-0000000000d8', '20 personas', 20, 34990);

-- Alérgenos: 1 gluten, 2 lactosa, 3 huevo, 4 frutos secos, 5 maní, 6 soya
INSERT INTO producto_alergenos VALUES
 ('00000000-0000-0000-0000-0000000000c4', 1), ('00000000-0000-0000-0000-0000000000c4', 2), ('00000000-0000-0000-0000-0000000000c4', 3),
 ('00000000-0000-0000-0000-0000000000c5', 1), ('00000000-0000-0000-0000-0000000000c5', 3), ('00000000-0000-0000-0000-0000000000c5', 4),
 ('00000000-0000-0000-0000-0000000000c6', 1), ('00000000-0000-0000-0000-0000000000c6', 2), ('00000000-0000-0000-0000-0000000000c6', 3),
 ('00000000-0000-0000-0000-0000000000d1', 1), ('00000000-0000-0000-0000-0000000000d1', 6),
 ('00000000-0000-0000-0000-0000000000d2', 1), ('00000000-0000-0000-0000-0000000000d2', 6),
 ('00000000-0000-0000-0000-0000000000d4', 1), ('00000000-0000-0000-0000-0000000000d4', 2),
 ('00000000-0000-0000-0000-0000000000d5', 1), ('00000000-0000-0000-0000-0000000000d5', 2), ('00000000-0000-0000-0000-0000000000d5', 3),
 ('00000000-0000-0000-0000-0000000000d6', 1), ('00000000-0000-0000-0000-0000000000d6', 3),
 ('00000000-0000-0000-0000-0000000000d7', 1), ('00000000-0000-0000-0000-0000000000d7', 2), ('00000000-0000-0000-0000-0000000000d7', 3),
 ('00000000-0000-0000-0000-0000000000d8', 1), ('00000000-0000-0000-0000-0000000000d8', 2), ('00000000-0000-0000-0000-0000000000d8', 3);

-- ---------- Packs sorpresa de hoy ----------
INSERT INTO packs_merma (pasteleria_id, titulo, descripcion, precio_original, precio, kg_estimados, cantidad, disponibles, retiro_desde, retiro_hasta) VALUES
 ('00000000-0000-0000-0000-0000000000b2', 'Pack vegano', 'Cupcakes y galletas del día.', 9000, 3990, 1.0, 4, 4, now(), now() + interval '8 hours'),
 ('00000000-0000-0000-0000-0000000000b3', 'Pack de galletas', 'Una docena surtida.', 8000, 3490, 0.8, 6, 6, now(), now() + interval '8 hours');

-- ---------- Reseñas (para que cada pastelería tenga su color de estrellas) ----------
-- Se crea un pedido entregado por reseña, porque solo se reseña lo entregado.
DO $$
DECLARE
    r RECORD;
    i INT;
    ped UUID;
BEGIN
    FOR r IN SELECT * FROM (VALUES
        ('00000000-0000-0000-0000-0000000000b1'::uuid, ARRAY[5,5,5,5,4,5,5,5]),   -- Doña Rosa: 4,9 ultra
        ('00000000-0000-0000-0000-0000000000b2'::uuid, ARRAY[5,4,5,4,5,5]),       -- Lila Vegana: 4,7 verde
        ('00000000-0000-0000-0000-0000000000b3'::uuid, ARRAY[4,4,5,4,4]),         -- La Miga Feliz: 4,2 verde
        ('00000000-0000-0000-0000-0000000000b4'::uuid, ARRAY[3,4,3,4,3])          -- Dulce Nube: 3,4 amarillo
    ) AS t(pasteleria, notas) LOOP
        FOR i IN 1 .. array_length(r.notas, 1) LOOP
            INSERT INTO pedidos (clienta_id, pasteleria_id, tipo_entrega, entrega_programada, estado)
            VALUES (CASE WHEN i % 2 = 0 THEN '00000000-0000-0000-0000-000000000003'::uuid ELSE '00000000-0000-0000-0000-000000000004'::uuid END,
                    r.pasteleria, 'retiro', now() - (i || ' days')::interval, 'entregado')
            RETURNING id INTO ped;
            INSERT INTO resenas (pedido_id, clienta_id, pasteleria_id, estrellas, texto)
            VALUES (ped, CASE WHEN i % 2 = 0 THEN '00000000-0000-0000-0000-000000000003'::uuid ELSE '00000000-0000-0000-0000-000000000004'::uuid END,
                    r.pasteleria, r.notas[i],
                    (ARRAY['Riquísima, volvería a pedir.', 'Llegó a la hora y muy bien presentada.', 'Buena, aunque un poco dulce para mi gusto.', 'La mejor del barrio.'])[1 + (i % 4)]);
        END LOOP;
    END LOOP;
END $$;
