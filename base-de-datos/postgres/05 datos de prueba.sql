/* =====================================================================
   EMPRENDULCE, archivo 05: datos de prueba (opcional)
   Los mismos personajes del prototipo: Camila, Doña Rosa y el admin.
   No correr en producción.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

-- Usuarios (los firebase_uid son de mentira)
INSERT INTO usuarios (id, firebase_uid, rol, nombre, correo, telefono, dos_pasos_activa, acepta_ofertas) VALUES
 ('00000000-0000-0000-0000-000000000001', 'fb-admin-001',  'admin',      'Rodrigo Concha', 'admin@emprendulce.cl', '+56911111111', TRUE,  FALSE),
 ('00000000-0000-0000-0000-000000000002', 'fb-rosa-002',   'pasteleria', 'Rosa Muñoz',     'rosa@donarosa.cl',     '+56922222222', TRUE,  FALSE),
 ('00000000-0000-0000-0000-000000000003', 'fb-camila-003', 'cliente',    'Camila Soto',    'camila@gmail.com',     '+56933333333', TRUE,  TRUE),
 ('00000000-0000-0000-0000-000000000004', 'fb-andrea-004', 'cliente',    'Andrea Pérez',   'andrea@gmail.com',     NULL,           FALSE, FALSE);

INSERT INTO direcciones (id, usuario_id, alias, calle, numero, depto, comuna, ubicacion, principal) VALUES
 ('00000000-0000-0000-0000-0000000000d1', '00000000-0000-0000-0000-000000000003', 'Casa', 'Los Aromos', '456', '32', 'Puente Alto',
  ST_MakePoint(-70.5752, -33.6110)::geography, TRUE);

-- Postulación aprobada de Doña Rosa y una rechazada
INSERT INTO postulaciones (id, usuario_id, nombre_pasteleria, rut, comuna, estado) VALUES
 ('00000000-0000-0000-0000-0000000000a1', '00000000-0000-0000-0000-000000000002', 'Pastelería Doña Rosa', '12345678-5', 'Puente Alto', 'en_revision'),
 ('00000000-0000-0000-0000-0000000000a2', '00000000-0000-0000-0000-000000000004', 'Dulce Nube', '98765432-1', 'La Florida', 'en_revision');
UPDATE postulaciones SET estado = 'aprobada', revisada_por = '00000000-0000-0000-0000-000000000001'
 WHERE id = '00000000-0000-0000-0000-0000000000a1';
UPDATE postulaciones SET estado = 'rechazada', revisada_por = '00000000-0000-0000-0000-000000000001',
       motivo_rechazo = 'Falta la resolución sanitaria del local.'
 WHERE id = '00000000-0000-0000-0000-0000000000a2';

INSERT INTO pastelerias (id, usuario_id, postulacion_id, nombre, slug, rut, historia, direccion, comuna, ubicacion, verificada) VALUES
 ('00000000-0000-0000-0000-0000000000b1', '00000000-0000-0000-0000-000000000002', '00000000-0000-0000-0000-0000000000a1',
  'Pastelería Doña Rosa', 'dona-rosa', '12345678-5',
  'Todo partió en 2012 en la cocina de mi casa. Mi abuela me dejó su cuaderno de recetas.',
  'Av. Concha y Toro 1234', 'Puente Alto', ST_MakePoint(-70.5800, -33.6050)::geography, TRUE);

INSERT INTO horarios (pasteleria_id, dia, abre, cierra)
SELECT '00000000-0000-0000-0000-0000000000b1', d, '09:00', '21:00' FROM generate_series(1, 5) d;
INSERT INTO horarios (pasteleria_id, dia, abre, cierra) VALUES ('00000000-0000-0000-0000-0000000000b1', 6, '10:00', '20:00');

-- Catálogo
INSERT INTO categorias (nombre, slug, icono) VALUES
 ('Tortas', 'tortas', 'torta'), ('Pasteles', 'pasteles', 'pastel'), ('Cupcakes', 'cupcakes', 'cupcake'),
 ('Galletas', 'galletas', 'galletas'), ('Kuchen', 'kuchen', 'kuchen'), ('Veganos', 'veganos', 'hoja');
INSERT INTO alergenos (nombre) VALUES ('Gluten'), ('Lactosa'), ('Huevo'), ('Frutos secos'), ('Maní'), ('Soya');

INSERT INTO productos (id, pasteleria_id, categoria_id, nombre, descripcion, personalizable) VALUES
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-0000000000b1', 1, 'Torta tres leches', 'La receta de la abuela, bien húmeda.', TRUE),
 ('00000000-0000-0000-0000-0000000000c2', '00000000-0000-0000-0000-0000000000b1', 2, 'Pie de limón', 'Merengue tostado y limón de Pica.', FALSE),
 ('00000000-0000-0000-0000-0000000000c3', '00000000-0000-0000-0000-0000000000b1', 4, 'Galletas de avena', 'Pack de 6, con pasas.', FALSE);
INSERT INTO tamanos_producto (id, producto_id, nombre, porciones, precio) VALUES
 ('00000000-0000-0000-0000-0000000000e1', '00000000-0000-0000-0000-0000000000c1', '15 personas', 15, 19990),
 ('00000000-0000-0000-0000-0000000000e2', '00000000-0000-0000-0000-0000000000c1', '25 personas', 25, 29990),
 ('00000000-0000-0000-0000-0000000000e3', '00000000-0000-0000-0000-0000000000c2', 'Entero',      10, 12990),
 ('00000000-0000-0000-0000-0000000000e4', '00000000-0000-0000-0000-0000000000c3', 'Pack de 6',  NULL, 2900);
INSERT INTO producto_alergenos VALUES
 ('00000000-0000-0000-0000-0000000000c1', 1), ('00000000-0000-0000-0000-0000000000c1', 2), ('00000000-0000-0000-0000-0000000000c1', 3),
 ('00000000-0000-0000-0000-0000000000c2', 1), ('00000000-0000-0000-0000-0000000000c2', 3), ('00000000-0000-0000-0000-0000000000c3', 1);

-- Inventario y receta de la tres leches
INSERT INTO ingredientes (id, pasteleria_id, nombre, unidad, stock, stock_minimo, costo_unidad) VALUES
 ('00000000-0000-0000-0000-0000000000f1', '00000000-0000-0000-0000-0000000000b1', 'Harina',          'kg',     12,  5, 1200),
 ('00000000-0000-0000-0000-0000000000f2', '00000000-0000-0000-0000-0000000000b1', 'Leche condensada','unidad',  4,  3, 1890),
 ('00000000-0000-0000-0000-0000000000f3', '00000000-0000-0000-0000-0000000000b1', 'Huevos',          'unidad', 60, 24,  180);
INSERT INTO receta_items VALUES
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-0000000000f1', 0.5),
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-0000000000f2', 2),
 ('00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-0000000000f3', 8);

-- Pack sorpresa de hoy
INSERT INTO packs_merma (id, pasteleria_id, titulo, precio_original, precio, kg_estimados, cantidad, disponibles, retiro_desde, retiro_hasta) VALUES
 ('00000000-0000-0000-0000-0000000000a9', '00000000-0000-0000-0000-0000000000b1', 'Pack sorpresa dulce', 12000, 4990, 1.5, 5, 5,
  now(), now() + interval '6 hours');

-- Conocimiento general de Miga (embedding de mentira; el real lo calcula el servicio de Miga)
INSERT INTO miga_documentos (fuente, titulo, contenido, embedding) VALUES
 ('politicas', 'Cancelaciones', 'Puedes cancelar sin costo hasta que la pastelería acepte el pedido.', array_fill(0.01::real, ARRAY[768])::vector),
 ('preguntas', 'Packs sorpresa', 'Los packs sorpresa son productos del día a mitad de precio. Se retiran en la pastelería.', array_fill(0.02::real, ARRAY[768])::vector);
