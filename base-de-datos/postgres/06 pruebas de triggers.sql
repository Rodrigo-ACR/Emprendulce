/* =====================================================================
   EMPRENDULCE, archivo 06: prueba de los triggers
   Corre un pedido completo de punta a punta dentro de una transacción
   y al final la deshace (ROLLBACK), así la base queda igual.
   Correr después del 05. Cada paso imprime lo que pasó (NOTICE).
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;
BEGIN;
SET LOCAL emprendulce.usuario = '00000000-0000-0000-0000-000000000002';

DO $$
DECLARE
    ped   UUID := '00000000-0000-0000-0000-000000000a01';
    r     RECORD;
    fallo BOOLEAN;
BEGIN
    -- 1. Camila pide una tres leches con despacho y un pack sorpresa
    INSERT INTO pedidos (id, clienta_id, pasteleria_id, tipo_entrega, direccion_id, entrega_programada, alergia_avisada)
    VALUES (ped, '00000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-0000000000b1',
            'despacho', '00000000-0000-0000-0000-0000000000d1', now() + interval '2 days', 'Frutos secos');
    INSERT INTO pedido_items (pedido_id, producto_id, tamano_id, nombre, cantidad, precio_unitario, personalizacion) VALUES
        (ped, '00000000-0000-0000-0000-0000000000c1', '00000000-0000-0000-0000-0000000000e1', 'Torta tres leches, 15 personas', 1, 19990, '{"texto":"Feliz cumple Tomi"}');
    INSERT INTO pedido_items (pedido_id, pack_id, nombre, cantidad, precio_unitario) VALUES
        (ped, '00000000-0000-0000-0000-0000000000a9', 'Pack sorpresa dulce', 2, 4990);

    SELECT codigo, subtotal, despacho, comision, total INTO r FROM pedidos WHERE id = ped;
    RAISE NOTICE '1. Pedido % | subtotal % | despacho % | comision % | total %', r.codigo, r.subtotal, r.despacho, r.comision, r.total;
    ASSERT r.subtotal = 29970 AND r.despacho = 2990 AND r.total = 32960 AND r.comision = 2997, 'Totales mal calculados';
    ASSERT (SELECT disponibles FROM packs_merma WHERE id = '00000000-0000-0000-0000-0000000000a9') = 3, 'El pack no se descontó';
    RAISE NOTICE '   Pack sorpresa: quedan 3 de 5';

    -- 2. No se puede reservar más packs de los que hay
    fallo := FALSE;
    BEGIN
        INSERT INTO pedido_items (pedido_id, pack_id, nombre, cantidad, precio_unitario) VALUES (ped, '00000000-0000-0000-0000-0000000000a9', 'Pack', 9, 4990);
    EXCEPTION WHEN raise_exception THEN fallo := TRUE; RAISE NOTICE '2. Bloqueado: %', SQLERRM;
    END;
    ASSERT fallo, 'Dejó reservar packs de más';

    -- 3. Pago aprobado: boleta y pedido pagado con 15 minutos para aceptar
    INSERT INTO pagos (pedido_id, proveedor, token_proveedor, estado, monto) VALUES (ped, 'webpay', 'tbk-prueba-001', 'aprobado', 32960);
    SELECT p.estado, p.aceptar_antes, g.boleta INTO r FROM pedidos p JOIN pagos g ON g.pedido_id = p.id WHERE p.id = ped;
    RAISE NOTICE '3. Estado % | boleta % | aceptar antes de las %', r.estado, r.boleta, to_char(r.aceptar_antes, 'HH24:MI');
    ASSERT r.estado = 'pagado' AND r.boleta IS NOT NULL, 'El pago no actualizó el pedido';

    -- 4. Un pago con monto distinto se rechaza
    fallo := FALSE;
    BEGIN
        INSERT INTO pagos (pedido_id, proveedor, token_proveedor, estado, monto) VALUES (ped, 'webpay', 'tbk-prueba-002', 'aprobado', 100);
    EXCEPTION WHEN raise_exception THEN fallo := TRUE; RAISE NOTICE '4. Bloqueado: %', SQLERRM;
    END;
    ASSERT fallo, 'Aceptó un pago con monto distinto';

    -- 5. Preparando: se descuentan ingredientes y avisa stock bajo
    UPDATE pedidos SET estado = 'aceptado' WHERE id = ped;
    UPDATE pedidos SET estado = 'preparando' WHERE id = ped;
    SELECT stock INTO r FROM ingredientes WHERE nombre = 'Leche condensada';
    RAISE NOTICE '5. Leche condensada quedó en % (mínimo 3, se avisa a la app)', r.stock;
    ASSERT r.stock = 2, 'No se descontó el inventario';

    -- 6. No se puede reseñar antes de entregar
    fallo := FALSE;
    BEGIN
        INSERT INTO resenas (pedido_id, clienta_id, pasteleria_id, estrellas, texto) VALUES (ped, '00000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-0000000000b1', 5, 'Rica');
    EXCEPTION WHEN raise_exception THEN fallo := TRUE; RAISE NOTICE '6. Bloqueado: %', SQLERRM;
    END;
    ASSERT fallo, 'Dejó reseñar sin entregar';

    -- 7. Entregado, reseña y promedio de estrellas
    UPDATE pedidos SET estado = 'listo'     WHERE id = ped;
    UPDATE pedidos SET estado = 'en_camino' WHERE id = ped;
    UPDATE pedidos SET estado = 'entregado' WHERE id = ped;
    INSERT INTO resenas (pedido_id, clienta_id, pasteleria_id, estrellas, texto)
    VALUES (ped, '00000000-0000-0000-0000-000000000003', '00000000-0000-0000-0000-0000000000b1', 5, 'Increíble <script>alert(1)</script>');
    SELECT promedio_estrellas, total_resenas INTO r FROM pastelerias WHERE id = '00000000-0000-0000-0000-0000000000b1';
    RAISE NOTICE '7. Doña Rosa: % estrellas con % reseña(s). Texto guardado: "%"', r.promedio_estrellas, r.total_resenas, (SELECT texto FROM resenas WHERE pedido_id = ped);
    ASSERT r.promedio_estrellas = 5.0 AND r.total_resenas = 1, 'No se recalculó el promedio';
    ASSERT (SELECT texto FROM resenas WHERE pedido_id = ped) NOT LIKE '%<script>%', 'No limpió el HTML';
    ASSERT (SELECT color_estrellas FROM v_pastelerias_publicas WHERE slug = 'dona-rosa') = 'ultra', 'Color de estrellas mal';

    -- 8. Ocultar la reseña baja el total
    UPDATE resenas SET estado = 'oculta' WHERE pedido_id = ped;
    ASSERT (SELECT total_resenas FROM pastelerias WHERE slug = 'dona-rosa') = 0, 'Ocultar no recalculó';
    RAISE NOTICE '8. Reseña oculta: el total volvió a 0';

    -- 9. Un pedido entregado no se puede cambiar
    fallo := FALSE;
    BEGIN
        UPDATE pedidos SET estado = 'cancelado' WHERE id = ped;
    EXCEPTION WHEN raise_exception THEN fallo := TRUE; RAISE NOTICE '9. Bloqueado: %', SQLERRM;
    END;
    ASSERT fallo, 'Dejó cambiar un pedido entregado';

    -- 10. Historial completo
    RAISE NOTICE '10. Historial: %', (SELECT string_agg(estado::text, ' > ' ORDER BY id) FROM pedido_estados WHERE pedido_id = ped);
    ASSERT (SELECT count(*) FROM pedido_estados WHERE pedido_id = ped) = 7, 'Historial incompleto';

    -- 11. Una pastelería no puede apagar la verificación en dos pasos
    fallo := FALSE;
    BEGIN
        UPDATE usuarios SET dos_pasos_activa = FALSE WHERE correo = 'rosa@donarosa.cl';
    EXCEPTION WHEN check_violation THEN fallo := TRUE; RAISE NOTICE '11. Bloqueado: la pastelería debe tener la verificación en dos pasos';
    END;
    ASSERT fallo, 'La pastelería pudo apagar los dos pasos';

    -- 12. Packs cerca de Camila
    RAISE NOTICE '12. Packs a menos de 3 km: %', (SELECT string_agg(titulo || ' a ' || distancia_km || ' km', ', ') FROM packs_cerca(-33.6110, -70.5752, 3));

    -- 13. Auditoría
    RAISE NOTICE '13. Cambios auditados: %', (SELECT count(*) FROM auditoria);
    RAISE NOTICE 'TODAS LAS PRUEBAS PASARON';
END $$;

ROLLBACK;
