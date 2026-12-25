/* =====================================================================
   EMPRENDULCE, archivo 25: más reseñas de prueba (opcional)
   - 4 clientas y clientes de prueba nuevos, con avatar.
   - A cada pastelería activa le agrega 6 reseñas de los últimos días, sobre sus productos:
     de distintas notas, algunas sin texto (solo estrellas) y la mitad ya respondidas,
     para probar la pestaña Reseñas del panel (las sin responder quedan primero).
   Se puede correr más de una vez: si la pastelería ya tiene reseñas de estas cuentas, se la salta.
   Correr después del 24. No correr en producción.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- ---------- Cuentas de prueba (sin Firebase: no pueden iniciar sesión) ----------
INSERT INTO usuarios (id, firebase_uid, rol, nombre, correo, telefono, avatar) VALUES
 ('00000000-0000-0000-0000-000000000207', 'demo-antonia-207', 'cliente', 'Antonia Rojas',    'antonia.demo@emprendulce.cl',  '+56920000207', '{"avatar": "usuario-05", "colores": {}}'),
 ('00000000-0000-0000-0000-000000000208', 'demo-tomas-208',   'cliente', 'Tomás Fuentes',    'tomas.demo@emprendulce.cl',    '+56920000208', '{"avatar": "usuario-12", "colores": {}}'),
 ('00000000-0000-0000-0000-000000000209', 'demo-isidora-209', 'cliente', 'Isidora Vergara',  'isidora.demo@emprendulce.cl',  '+56920000209', '{"avatar": "usuario-08", "colores": {}}'),
 ('00000000-0000-0000-0000-000000000210', 'demo-vicente-210', 'cliente', 'Vicente Araya',    'vicente.demo@emprendulce.cl',  '+56920000210', '{"avatar": "robot", "colores": {}}')
ON CONFLICT (id) DO NOTHING;

-- ---------- Reseñas ----------
-- Por cada reseña se crea un pedido entregado de esa clienta (solo se reseña lo entregado).
DO $$
DECLARE
    pa RECORD;
    prods UUID[];
    i INT;
    n INT := 0;
    ped UUID;
    clienta UUID;
    clientas UUID[] := ARRAY['00000000-0000-0000-0000-000000000207', '00000000-0000-0000-0000-000000000208',
                             '00000000-0000-0000-0000-000000000209', '00000000-0000-0000-0000-000000000210']::uuid[];
    -- Seis reseñas: estrellas, texto (NULL = solo estrellas), respuesta (NULL = sin responder) y hace cuántos días
    notas INT[] := ARRAY[5, 4, 2, 5, 3, 5];
    textos TEXT[] := ARRAY[
        '¡Lo mejor que he probado este año! Llegó a la hora y se notaba recién hecho.',
        NULL,
        'El sabor estaba bien, pero llegó media hora tarde y un poco desarmado.',
        'Pedí para el cumpleaños de mi mamá y quedó feliz. Súper buena atención por WhatsApp.',
        'Rico, aunque esperaba un poco más de relleno por el precio.',
        'Ya es mi pastelería de confianza, siempre cumplen.'];
    respuestas TEXT[] := ARRAY[
        NULL,
        NULL,
        NULL,
        '¡Qué alegría! Saludos a tu mamá y gracias por elegirnos para su día.',
        'Gracias por contarnos, lo vamos a tener en cuenta para la próxima.',
        '¡Gracias por la confianza! Nos encanta tenerte por aquí.'];
    dias INT[] := ARRAY[1, 2, 3, 6, 8, 10];
BEGIN
    FOR pa IN
        SELECT p.id FROM pastelerias p
        WHERE p.estado = 'activa'
          AND NOT EXISTS (SELECT 1 FROM resenas r WHERE r.pasteleria_id = p.id AND r.clienta_id = ANY (clientas))
        ORDER BY p.nombre
    LOOP
        -- Sus productos visibles (si no tiene, la reseña queda sin producto)
        SELECT array_agg(x.id ORDER BY x.nombre) INTO prods
        FROM productos x WHERE x.pasteleria_id = pa.id AND x.visible AND x.eliminado_en IS NULL;
        FOR i IN 1 .. 6 LOOP
            clienta := clientas[1 + ((i - 1) % 4)];
            INSERT INTO pedidos (clienta_id, pasteleria_id, tipo_entrega, entrega_programada, estado)
            VALUES (clienta, pa.id, 'retiro', now() - (dias[i] || ' days')::interval, 'entregado')
            RETURNING id INTO ped;
            INSERT INTO resenas (pedido_id, clienta_id, pasteleria_id, producto_id, estrellas, texto, respuesta, respondida_en, creado_en)
            VALUES (ped, clienta, pa.id,
                    CASE WHEN prods IS NULL THEN NULL ELSE prods[1 + ((i - 1) % array_length(prods, 1))] END,
                    notas[i], textos[i], respuestas[i],
                    CASE WHEN respuestas[i] IS NULL THEN NULL ELSE now() - ((dias[i] - 1) || ' days')::interval END,
                    now() - (dias[i] || ' days')::interval);
        END LOOP;
        n := n + 1;
    END LOOP;
    RAISE NOTICE 'Reseñas listas: % pastelerías recibieron 6 reseñas cada una.', n;
END $$;
