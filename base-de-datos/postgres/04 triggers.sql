/* =====================================================================
   EMPRENDULCE, archivo 04: triggers
   Reglas que la base de datos cumple sola, aunque un microservicio se equivoque.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

/* ---------------------------------------------------------------------
   1. Fecha de actualización automática
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_actualizado_en() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.actualizado_en := now();
    RETURN NEW;
END $$;

CREATE TRIGGER usuarios_actualizado    BEFORE UPDATE ON usuarios    FOR EACH ROW EXECUTE FUNCTION tg_actualizado_en();
CREATE TRIGGER pastelerias_actualizado BEFORE UPDATE ON pastelerias FOR EACH ROW EXECUTE FUNCTION tg_actualizado_en();
CREATE TRIGGER productos_actualizado   BEFORE UPDATE ON productos   FOR EACH ROW EXECUTE FUNCTION tg_actualizado_en();
CREATE TRIGGER pedidos_actualizado     BEFORE UPDATE ON pedidos     FOR EACH ROW EXECUTE FUNCTION tg_actualizado_en();

/* ---------------------------------------------------------------------
   2. Promedio de estrellas de la pastelería
   Cada vez que se crea, cambia, oculta o borra una reseña,
   se recalcula el promedio y el total (solo cuentan las publicadas).
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_recalcular_estrellas() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    pid UUID := COALESCE(NEW.pasteleria_id, OLD.pasteleria_id);
BEGIN
    UPDATE pastelerias p
       SET promedio_estrellas = COALESCE(r.promedio, 0),
           total_resenas      = r.total
      FROM (SELECT round(avg(estrellas)::numeric, 1) AS promedio, count(*) AS total
              FROM resenas WHERE pasteleria_id = pid AND estado = 'publicada') r
     WHERE p.id = pid;
    RETURN NULL;
END $$;

CREATE TRIGGER resenas_estrellas
AFTER INSERT OR DELETE OR UPDATE OF estrellas, estado ON resenas
FOR EACH ROW EXECUTE FUNCTION tg_recalcular_estrellas();

/* ---------------------------------------------------------------------
   3. Solo se reseña un pedido propio y entregado
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_validar_resena() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    ped RECORD;
BEGIN
    SELECT clienta_id, pasteleria_id, estado INTO ped FROM pedidos WHERE id = NEW.pedido_id;
    IF ped.clienta_id <> NEW.clienta_id THEN
        RAISE EXCEPTION 'Solo la clienta que hizo el pedido puede reseñarlo';
    END IF;
    IF ped.estado <> 'entregado' THEN
        RAISE EXCEPTION 'El pedido todavía no se entrega, no se puede reseñar';
    END IF;
    NEW.pasteleria_id := ped.pasteleria_id;    -- no se puede reseñar otra pastelería
    NEW.texto := regexp_replace(NEW.texto, '<[^>]*>', '', 'g');   -- sin etiquetas HTML
    RETURN NEW;
END $$;

CREATE TRIGGER resenas_validar BEFORE INSERT ON resenas
FOR EACH ROW EXECUTE FUNCTION tg_validar_resena();

/* ---------------------------------------------------------------------
   4. Totales del pedido
   Se recalculan cuando cambian los items. La comisión sale de la pastelería.
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_totales_pedido() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    pid UUID := COALESCE(NEW.pedido_id, OLD.pedido_id);
BEGIN
    UPDATE pedidos p
       SET subtotal = s.subtotal,
           despacho = CASE WHEN p.tipo_entrega = 'despacho' THEN t.costo_despacho ELSE 0 END,
           comision = round(s.subtotal * t.comision),
           total    = s.subtotal + CASE WHEN p.tipo_entrega = 'despacho' THEN t.costo_despacho ELSE 0 END
      FROM (SELECT COALESCE(sum(cantidad * precio_unitario), 0) AS subtotal
              FROM pedido_items WHERE pedido_id = pid) s,
           pastelerias t
     WHERE p.id = pid AND t.id = p.pasteleria_id;
    RETURN NULL;
END $$;

CREATE TRIGGER pedido_items_totales
AFTER INSERT OR UPDATE OR DELETE ON pedido_items
FOR EACH ROW EXECUTE FUNCTION tg_totales_pedido();

/* ---------------------------------------------------------------------
   5. Packs sorpresa: descontar disponibles y no vender de más
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_reservar_pack() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.pack_id IS NULL THEN RETURN NEW; END IF;
    UPDATE packs_merma
       SET disponibles = disponibles - NEW.cantidad
     WHERE id = NEW.pack_id AND disponibles >= NEW.cantidad AND retiro_hasta > now();
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Ese pack sorpresa ya no está disponible';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER pedido_items_pack BEFORE INSERT ON pedido_items
FOR EACH ROW EXECUTE FUNCTION tg_reservar_pack();

/* ---------------------------------------------------------------------
   6. Historial de estados del pedido + aviso a Kafka
   Cada cambio de estado queda guardado y se avisa con pg_notify.
   El microservicio de pedidos escucha ese canal y publica el evento
   en Kafka, y notificaciones manda el correo que corresponde.
   También fija los 15 minutos para aceptar cuando se paga.
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_estado_pedido() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.estado = OLD.estado THEN RETURN NEW; END IF;

    -- No se puede revivir un pedido cancelado o entregado
    IF TG_OP = 'UPDATE' AND OLD.estado IN ('entregado', 'cancelado') THEN
        RAISE EXCEPTION 'El pedido % ya está %, no se puede cambiar', OLD.codigo, OLD.estado;
    END IF;

    IF NEW.estado = 'pagado' THEN
        NEW.aceptar_antes := now() + interval '15 minutes';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER pedidos_estado BEFORE INSERT OR UPDATE OF estado ON pedidos
FOR EACH ROW EXECUTE FUNCTION tg_estado_pedido();

-- Después de guardar: historial y aviso (el pedido ya existe, así que el historial lo puede apuntar)
CREATE FUNCTION tg_historial_pedido() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.estado = OLD.estado THEN RETURN NULL; END IF;

    INSERT INTO pedido_estados (pedido_id, estado, cambiado_por)
    VALUES (NEW.id, NEW.estado, NULLIF(current_setting('emprendulce.usuario', true), '')::uuid);

    PERFORM pg_notify('pedido_estado', json_build_object(
        'pedido', NEW.codigo, 'estado', NEW.estado,
        'clienta', NEW.clienta_id, 'pasteleria', NEW.pasteleria_id)::text);
    RETURN NULL;
END $$;

CREATE TRIGGER pedidos_historial AFTER INSERT OR UPDATE OF estado ON pedidos
FOR EACH ROW EXECUTE FUNCTION tg_historial_pedido();

/* ---------------------------------------------------------------------
   7. Descontar ingredientes cuando el pedido pasa a "preparando"
   y avisar si algo queda bajo el mínimo (alerta del inventario).
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_descontar_inventario() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    bajo RECORD;
BEGIN
    IF NEW.estado <> 'preparando' OR OLD.estado = 'preparando' THEN RETURN NULL; END IF;

    UPDATE ingredientes i
       SET stock = GREATEST(i.stock - u.total, 0)
      FROM (SELECT r.ingrediente_id, sum(r.cantidad * pi.cantidad) AS total
              FROM pedido_items pi JOIN receta_items r ON r.producto_id = pi.producto_id
             WHERE pi.pedido_id = NEW.id
             GROUP BY r.ingrediente_id) u
     WHERE i.id = u.ingrediente_id;

    FOR bajo IN SELECT id, nombre, stock FROM ingredientes
                 WHERE pasteleria_id = NEW.pasteleria_id AND stock < stock_minimo LOOP
        PERFORM pg_notify('stock_bajo', json_build_object(
            'pasteleria', NEW.pasteleria_id, 'ingrediente', bajo.nombre, 'stock', bajo.stock)::text);
    END LOOP;
    RETURN NULL;
END $$;

CREATE TRIGGER pedidos_inventario AFTER UPDATE OF estado ON pedidos
FOR EACH ROW EXECUTE FUNCTION tg_descontar_inventario();

/* ---------------------------------------------------------------------
   8. Postulaciones: fecha de revisión y regla de quién revisa
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_revisar_postulacion() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.estado IN ('aprobada', 'rechazada') AND OLD.estado NOT IN ('aprobada', 'rechazada') THEN
        IF NOT EXISTS (SELECT 1 FROM usuarios WHERE id = NEW.revisada_por AND rol = 'admin') THEN
            RAISE EXCEPTION 'Solo un administrador puede aprobar o rechazar una postulación';
        END IF;
        NEW.revisada_en := now();
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER postulaciones_revisar BEFORE UPDATE OF estado ON postulaciones
FOR EACH ROW EXECUTE FUNCTION tg_revisar_postulacion();

/* ---------------------------------------------------------------------
   9. Cotizaciones: al responder, vence en 48 horas
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_responder_cotizacion() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.estado = 'respondida' AND OLD.estado = 'enviada' THEN
        NEW.respondida_en := now();
        NEW.vence_en := now() + interval '48 hours';
    END IF;
    IF NEW.estado = 'aceptada' AND NEW.vence_en < now() THEN
        RAISE EXCEPTION 'La cotización ya venció, pide una nueva';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER cotizaciones_responder BEFORE UPDATE OF estado ON cotizaciones
FOR EACH ROW EXECUTE FUNCTION tg_responder_cotizacion();

/* ---------------------------------------------------------------------
   10. Pagos: número de boleta al aprobar y pedido pasa a "pagado"
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_pago_aprobado() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.estado = 'aprobado' AND (TG_OP = 'INSERT' OR OLD.estado <> 'aprobado') THEN
        IF NEW.monto <> (SELECT total FROM pedidos WHERE id = NEW.pedido_id) THEN
            RAISE EXCEPTION 'El monto pagado no calza con el total del pedido';
        END IF;
        NEW.boleta    := nextval('boleta_numero');
        NEW.pagado_en := now();
        UPDATE pedidos SET estado = 'pagado' WHERE id = NEW.pedido_id AND estado = 'pendiente_pago';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER pagos_aprobado BEFORE INSERT OR UPDATE OF estado ON pagos
FOR EACH ROW EXECUTE FUNCTION tg_pago_aprobado();

/* ---------------------------------------------------------------------
   11. Pastelerías: la verificación en dos pasos se activa sola
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_dos_pasos_pasteleria() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.rol = 'pasteleria' THEN NEW.dos_pasos_activa := TRUE; END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER usuarios_dos_pasos BEFORE INSERT OR UPDATE OF rol ON usuarios
FOR EACH ROW EXECUTE FUNCTION tg_dos_pasos_pasteleria();

/* ---------------------------------------------------------------------
   12. Auditoría de cambios sensibles
   El microservicio hace: SET LOCAL emprendulce.usuario = '<id>';
   --------------------------------------------------------------------- */
CREATE FUNCTION tg_auditar() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO auditoria (tabla, registro_id, accion, antes, despues, usuario_app)
    VALUES (TG_TABLE_NAME,
            COALESCE(NEW.id, OLD.id)::text,
            TG_OP,
            CASE WHEN TG_OP <> 'INSERT' THEN to_jsonb(OLD) - 'totp_secreto' - 'embedding' END,
            CASE WHEN TG_OP <> 'DELETE' THEN to_jsonb(NEW) - 'totp_secreto' - 'embedding' END,
            current_setting('emprendulce.usuario', true));
    RETURN NULL;
END $$;

CREATE TRIGGER auditar_productos     AFTER INSERT OR UPDATE OR DELETE ON productos     FOR EACH ROW EXECUTE FUNCTION tg_auditar();
CREATE TRIGGER auditar_pastelerias   AFTER UPDATE OR DELETE           ON pastelerias   FOR EACH ROW EXECUTE FUNCTION tg_auditar();
CREATE TRIGGER auditar_postulaciones AFTER UPDATE                     ON postulaciones FOR EACH ROW EXECUTE FUNCTION tg_auditar();
CREATE TRIGGER auditar_usuarios      AFTER UPDATE OF rol, dos_pasos_activa, eliminado_en ON usuarios FOR EACH ROW EXECUTE FUNCTION tg_auditar();
CREATE TRIGGER auditar_pagos         AFTER UPDATE                     ON pagos         FOR EACH ROW EXECUTE FUNCTION tg_auditar();

/* ---------------------------------------------------------------------
   13. Nivel Merma Cero de la semana (oro, plata, bronce)
   No es trigger: lo corre un job cada lunes a las 00:05.
   Oro: el 10 % que más kg salvó; plata: el siguiente 20 %; bronce: el resto con ventas.
   --------------------------------------------------------------------- */
CREATE FUNCTION calcular_niveles_merma() RETURNS void LANGUAGE sql AS $$
    WITH salvado AS (
        SELECT k.pasteleria_id, sum(k.kg_estimados * (k.cantidad - k.disponibles)) AS kg
          FROM packs_merma k
         WHERE k.retiro_hasta >= now() - interval '7 days'
         GROUP BY 1
        HAVING sum(k.cantidad - k.disponibles) > 0
    ), puesto AS (
        SELECT pasteleria_id, percent_rank() OVER (ORDER BY kg DESC) AS pr FROM salvado
    )
    UPDATE pastelerias p
       SET nivel = CASE WHEN x.pr IS NULL THEN NULL
                        WHEN x.pr <= 0.10 THEN 'oro'::nivel_merma
                        WHEN x.pr <= 0.30 THEN 'plata'::nivel_merma
                        ELSE 'bronce'::nivel_merma END
      FROM pastelerias q LEFT JOIN puesto x ON x.pasteleria_id = q.id
     WHERE p.id = q.id;
$$;
