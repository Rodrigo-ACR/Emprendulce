/* =====================================================================
   31. Más reseñas reportadas (datos de prueba)
   Marca algunas reseñas publicadas como reportadas por otra clienta,
   con distintos motivos, para probar la Moderación de reseñas del admin.
   No borra ni esconde nada: solo llena motivo_reporte, reportada_por y
   reportada_en. Se puede correr más de una vez: si ya hay 8 o más
   reseñas esperando revisión, no hace nada.
   ===================================================================== */
SET search_path TO catalogo, usuarios, pedidos, emprendulce, public;

DO $$
DECLARE
    -- Motivos que puede elegir una clienta al reportar
    motivos TEXT[] := ARRAY['Lenguaje ofensivo', 'Posible reseña falsa', 'Publicidad o spam',
                            'No habla del producto', 'Datos personales', 'Lenguaje ofensivo',
                            'Posible reseña falsa', 'Publicidad o spam'];
    pendientes INT;
    r RECORD;
    quien UUID;
    i INT := 0;
BEGIN
    -- Esta parte revisa cuántas reseñas ya esperan revisión, para no llenar la bandeja de más
    SELECT count(*) INTO pendientes FROM resenas
     WHERE reportada_en IS NOT NULL AND estado = 'publicada';
    IF pendientes >= 8 THEN
        RAISE NOTICE 'Ya hay % reseñas reportadas esperando revisión, no se agregan más', pendientes;
        RETURN;
    END IF;

    -- Esta parte elige reseñas publicadas sin reporte, repartidas entre pastelerías
    -- (una o dos por pastelería, mezclando notas altas y bajas)
    FOR r IN
        SELECT id, clienta_id FROM (
            SELECT id, clienta_id, pasteleria_id,
                   row_number() OVER (PARTITION BY pasteleria_id ORDER BY estrellas, creado_en) AS n
              FROM resenas
             WHERE estado = 'publicada' AND reportada_en IS NULL
        ) x
         WHERE n <= 2
         ORDER BY n, pasteleria_id
         LIMIT 8 - pendientes
    LOOP
        i := i + 1;
        -- Quien reporta es otra clienta (nunca la misma que escribió la reseña)
        SELECT id INTO quien FROM usuarios
         WHERE rol = 'cliente' AND id <> r.clienta_id AND eliminado_en IS NULL
         ORDER BY md5(id::text || i::text) LIMIT 1;
        IF quien IS NULL THEN CONTINUE; END IF;

        -- Esta parte guarda el reporte, con horas distintas para que se vea el orden en la bandeja
        UPDATE resenas
           SET motivo_reporte = motivos[i],
               reportada_por  = quien,
               reportada_en   = now() - ((9 - i) || ' hours')::interval,
               revisada_por   = NULL
         WHERE id = r.id;
    END LOOP;

    RAISE NOTICE 'Reseñas reportadas agregadas: %', i;
END $$;
