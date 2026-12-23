/* =====================================================================
   EMPRENDULCE, archivo 19: datos de prueba para UNA cuenta de clienta (opcional)
   Llena una cuenta que ya existe (creada desde la web) con:
   - 2 direcciones guardadas (Casa y Trabajo)
   - 4 pedidos en distintos estados: 2 entregados, 1 en camino y 1 en preparación,
     cada uno con su pago aprobado y su historial de estados
   - 1 reseña de un pedido entregado y 4 productos favoritos
   Los pedidos siguen el mismo camino que uno real: se crean esperando pago, los triggers
   calculan el total desde los productos, el pago aprobado los marca pagados y después avanzan de estado.
   Se corre diciendo el correo de la cuenta:
     psql ... -v correo=tu.correo@gmail.com -f "19 datos de una clienta.sql"
   Se puede correr más de una vez: lo que ya existe no se repite.
   No correr en producción.
   ===================================================================== */
\if :{?correo}
\else
  \echo 'Falta el correo: agrega  -v correo=tu.correo@gmail.com  al comando.'
  \quit
\endif

SET search_path TO emprendulce, public;
-- Guarda el correo para usarlo dentro de los bloques de abajo
SELECT set_config('emprendulce.correo_prueba', :'correo', false) AS correo_elegido;

-- ---------- Ayudantes temporales (se borran solos al terminar) ----------

-- Agrega un producto a un pedido, con el precio de su primer tamaño (el más barato) o del tamaño pedido
CREATE OR REPLACE FUNCTION pg_temp.agregar_item(ped UUID, producto TEXT, cantidad INT, tamano TEXT DEFAULT NULL, personalizacion JSONB DEFAULT NULL)
RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE
    t RECORD;
BEGIN
    -- Esta parte busca el producto dentro de la pastelería del pedido y elige el tamaño
    SELECT tp.id tamano_id, tp.precio, pr.id producto_id, pr.nombre INTO t
    FROM emprendulce.pedidos pe
    JOIN emprendulce.productos pr ON pr.pasteleria_id = pe.pasteleria_id AND pr.nombre = producto
    JOIN emprendulce.tamanos_producto tp ON tp.producto_id = pr.id
    WHERE pe.id = ped AND (tamano IS NULL OR tp.nombre = tamano)
    ORDER BY tp.precio LIMIT 1;
    IF t IS NULL THEN
        RAISE EXCEPTION 'No se encontró el producto "%" en la pastelería del pedido', producto;
    END IF;
    INSERT INTO emprendulce.pedido_items (pedido_id, producto_id, tamano_id, nombre, cantidad, precio_unitario, personalizacion)
    VALUES (ped, t.producto_id, t.tamano_id, t.nombre, cantidad, t.precio, personalizacion);
END $$;

-- Paga el pedido (pago de prueba aprobado por el total exacto) y lo hace avanzar hasta el estado pedido.
-- Después reparte las fechas del historial para que se vea como un pedido real (no todo al mismo segundo).
CREATE OR REPLACE FUNCTION pg_temp.pagar_y_avanzar(ped UUID, hasta TEXT, creado TIMESTAMPTZ)
RETURNS VOID LANGUAGE plpgsql AS $$
DECLARE
    pasos TEXT[] := ARRAY['aceptado', 'preparando', 'listo', 'en_camino', 'entregado'];
    paso TEXT;
    es_retiro BOOLEAN;
    n INT := 0;
BEGIN
    -- 1. Pago de prueba aprobado (el trigger revisa que el monto sea el total y lo marca pagado)
    INSERT INTO emprendulce.pagos (pedido_id, proveedor, token_proveedor, estado, monto)
    SELECT ped, 'webpay', 'prueba-' || ped, 'aprobado', total FROM emprendulce.pedidos WHERE id = ped;
    -- 2. Avanza paso a paso (los retiros no pasan por "en camino")
    SELECT tipo_entrega = 'retiro' INTO es_retiro FROM emprendulce.pedidos WHERE id = ped;
    FOREACH paso IN ARRAY pasos LOOP
        EXIT WHEN (SELECT estado::text FROM emprendulce.pedidos WHERE id = ped) = hasta;
        CONTINUE WHEN paso = 'en_camino' AND es_retiro;
        UPDATE emprendulce.pedidos SET estado = paso::emprendulce.estado_pedido WHERE id = ped;
    END LOOP;
    -- 3. Fechas: el pedido y su historial parten en "creado", con 40 minutos entre cada cambio
    UPDATE emprendulce.pedidos SET creado_en = creado WHERE id = ped;
    UPDATE emprendulce.pagos SET pagado_en = creado + interval '2 minutes', creado_en = creado WHERE pedido_id = ped;
    FOR paso IN SELECT id::text FROM emprendulce.pedido_estados WHERE pedido_id = ped ORDER BY id LOOP
        UPDATE emprendulce.pedido_estados SET creado_en = creado + (n * interval '40 minutes') WHERE id = paso::bigint;
        n := n + 1;
    END LOOP;
END $$;

-- ---------- Los datos de la clienta ----------
DO $$
DECLARE
    yo UUID;
    casa UUID;
    trabajo UUID;
    ped UUID;
BEGIN
    -- 1. Busca la cuenta. Tiene que existir y ser de clienta (las cuentas se crean desde la web, con Firebase).
    SELECT id INTO yo FROM usuarios
    WHERE correo = current_setting('emprendulce.correo_prueba') AND rol = 'cliente' AND eliminado_en IS NULL;
    IF yo IS NULL THEN
        RAISE EXCEPTION 'No hay una cuenta de clienta con el correo %. Primero créala desde la web (Registrarse).',
            current_setting('emprendulce.correo_prueba');
    END IF;

    -- 2. Direcciones guardadas: Casa (la principal) y Trabajo
    SELECT id INTO casa FROM direcciones WHERE usuario_id = yo AND alias = 'Casa';
    IF casa IS NULL THEN
        INSERT INTO direcciones (usuario_id, alias, calle, numero, comuna, referencia, ubicacion, principal)
        VALUES (yo, 'Casa', 'Av. Concha y Toro', '2890', 'Puente Alto', 'Casa con reja verde, tocar el timbre',
                ST_MakePoint(-70.5770, -33.5960)::geography, TRUE)
        RETURNING id INTO casa;
    END IF;
    SELECT id INTO trabajo FROM direcciones WHERE usuario_id = yo AND alias = 'Trabajo';
    IF trabajo IS NULL THEN
        INSERT INTO direcciones (usuario_id, alias, calle, numero, depto, comuna, referencia, ubicacion, principal)
        VALUES (yo, 'Trabajo', 'Av. Providencia', '1650', 'Of. 402', 'Providencia', 'Dejar en conserjería',
                ST_MakePoint(-70.6140, -33.4260)::geography, FALSE)
        RETURNING id INTO trabajo;
    END IF;

    -- 3. Pedidos (solo si esta cuenta todavía no tiene los de prueba)
    IF EXISTS (SELECT 1 FROM pedidos WHERE clienta_id = yo AND nota LIKE 'Pedido de prueba%') THEN
        RAISE NOTICE 'La cuenta ya tenía sus pedidos de prueba: no se agregan otra vez.';
    ELSE
        -- 3a. Pastel Suggar: entregado hace 10 días, despacho a la casa. Con reseña.
        INSERT INTO pedidos (clienta_id, pasteleria_id, tipo_entrega, direccion_id, entrega_programada, nota)
        SELECT yo, id, 'despacho', casa, now() - interval '10 days', 'Pedido de prueba: para la once del domingo'
        FROM pastelerias WHERE nombre = 'Pastel Suggar' RETURNING id INTO ped;
        IF ped IS NOT NULL THEN
            PERFORM pg_temp.agregar_item(ped, 'Empolvados', 2);
            PERFORM pg_temp.agregar_item(ped, 'Cachitos de crema', 1);
            PERFORM pg_temp.pagar_y_avanzar(ped, 'entregado', now() - interval '10 days 4 hours');
            INSERT INTO resenas (pedido_id, clienta_id, pasteleria_id, producto_id, estrellas, texto, creado_en)
            SELECT ped, yo, pe.pasteleria_id, pr.id, 5, 'Los empolvados igualitos a los de antes. Llegaron a la hora y bien cuidados.',
                   now() - interval '9 days'
            FROM pedidos pe JOIN productos pr ON pr.pasteleria_id = pe.pasteleria_id AND pr.nombre = 'Empolvados'
            WHERE pe.id = ped;
        ELSE
            RAISE NOTICE 'No está Pastel Suggar (corre primero el archivo 18): se saltan sus pedidos.';
        END IF;

        -- 3b. El Kuchen del Sur: entregado hace 25 días, retiro en el local
        ped := NULL;
        INSERT INTO pedidos (clienta_id, pasteleria_id, tipo_entrega, entrega_programada, nota)
        SELECT yo, id, 'retiro', now() - interval '25 days', 'Pedido de prueba: cumpleaños de la abuela'
        FROM pastelerias WHERE slug = 'el-kuchen-del-sur' RETURNING id INTO ped;
        IF ped IS NOT NULL THEN
            PERFORM pg_temp.agregar_item(ped, 'Kuchen de murta', 1);
            PERFORM pg_temp.agregar_item(ped, 'Kuchen de nuez', 1);
            PERFORM pg_temp.pagar_y_avanzar(ped, 'entregado', now() - interval '25 days 5 hours');
        END IF;

        -- 3c. Pastel Suggar: en camino ahora mismo a la oficina, torta con texto
        ped := NULL;
        INSERT INTO pedidos (clienta_id, pasteleria_id, tipo_entrega, direccion_id, entrega_programada, nota, alergia_avisada)
        SELECT yo, id, 'despacho', trabajo, now() + interval '30 minutes', 'Pedido de prueba: celebración en la oficina', 'Una persona es alérgica al maní'
        FROM pastelerias WHERE nombre = 'Pastel Suggar' RETURNING id INTO ped;
        IF ped IS NOT NULL THEN
            PERFORM pg_temp.agregar_item(ped, 'Torta de piña', 1, '15 personas', '{"texto": "Feliz aniversario equipo"}');
            PERFORM pg_temp.pagar_y_avanzar(ped, 'en_camino', now() - interval '3 hours');
        END IF;

        -- 3d. Cacao y Más: en preparación, para retirar mañana
        ped := NULL;
        INSERT INTO pedidos (clienta_id, pasteleria_id, tipo_entrega, entrega_programada, nota)
        SELECT yo, id, 'retiro', now() + interval '1 day', 'Pedido de prueba: antojo de chocolate'
        FROM pastelerias WHERE slug = 'cacao-y-mas' RETURNING id INTO ped;
        IF ped IS NOT NULL THEN
            PERFORM pg_temp.agregar_item(ped, 'Brownies con nueces', 2);
            PERFORM pg_temp.agregar_item(ped, 'Trufas de chocolate', 1);
            PERFORM pg_temp.pagar_y_avanzar(ped, 'preparando', now() - interval '1 hour');
        END IF;
    END IF;

    -- 4. Favoritos (los que existan)
    INSERT INTO favoritos (usuario_id, producto_id)
    SELECT yo, pr.id FROM productos pr JOIN pastelerias pa ON pa.id = pr.pasteleria_id
    WHERE (pa.nombre, pr.nombre) IN (('Pastel Suggar', 'Empolvados'), ('El Kuchen del Sur', 'Kuchen de murta'),
                                     ('Petit Macaron', 'Macarons surtidos'), ('Cacao y Más', 'Torta de chocolate intenso'))
    ON CONFLICT DO NOTHING;

    RAISE NOTICE 'Listo: datos de prueba cargados para %.', current_setting('emprendulce.correo_prueba');
END $$;
