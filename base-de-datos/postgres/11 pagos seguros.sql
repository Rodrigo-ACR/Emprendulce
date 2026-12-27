/* =====================================================================
   11. Pagos seguros (hallazgos 1 y 2 de la auditoría)
   - Un pedido no se puede cobrar dos veces: solo un pago aprobado por pedido,
     y el trigger no aprueba un pago si el pedido ya no está esperando pago.
   - Estados nuevos:
       por_confirmar        Transbank no respondió al confirmar: se consulta después antes de decidir
       reembolso_pendiente  hay que devolver la plata; se reintenta hasta que Transbank lo acepte
   - Columnas para los reintentos.
   Se puede correr sobre una base que ya existe: no borra nada.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;
SET client_min_messages = warning;   -- sin avisos de "ya existe" al correrla de nuevo

-- Estados nuevos del pago (cada ALTER TYPE va solo, fuera de una transacción)
ALTER TYPE estado_pago ADD VALUE IF NOT EXISTS 'por_confirmar';
ALTER TYPE estado_pago ADD VALUE IF NOT EXISTS 'reembolso_pendiente';

-- Para reintentar sin quedarse pegado en un pago que falla siempre
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS intentos     INTEGER NOT NULL DEFAULT 0;
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS ultimo_error VARCHAR(300);
ALTER TABLE pagos ADD COLUMN IF NOT EXISTS revisar_en   TIMESTAMPTZ;     -- cuándo toca el próximo intento

-- Un solo pago aprobado por pedido: aunque el código fallara, la base no deja aprobar el segundo
CREATE UNIQUE INDEX IF NOT EXISTS pagos_un_aprobado_por_pedido ON pagos (pedido_id) WHERE estado = 'aprobado';

-- Índice para la tarea que revisa los pagos sin resolver
CREATE INDEX IF NOT EXISTS pagos_sin_resolver_idx ON pagos (revisar_en)
    WHERE estado IN ('por_confirmar', 'reembolso_pendiente');

-- El trigger ahora también revisa que el pedido siga esperando pago
CREATE OR REPLACE FUNCTION tg_pago_aprobado() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.estado = 'aprobado' AND (TG_OP = 'INSERT' OR OLD.estado <> 'aprobado') THEN
        IF NEW.monto <> (SELECT total FROM pedidos WHERE id = NEW.pedido_id) THEN
            RAISE EXCEPTION 'El monto pagado no calza con el total del pedido';
        END IF;
        IF (SELECT estado FROM pedidos WHERE id = NEW.pedido_id) <> 'pendiente_pago' THEN
            RAISE EXCEPTION 'El pedido ya no está esperando pago: no se puede aprobar otro pago';
        END IF;
        NEW.boleta    := nextval('boleta_numero');
        NEW.pagado_en := now();
        UPDATE pedidos SET estado = 'pagado' WHERE id = NEW.pedido_id AND estado = 'pendiente_pago';
    END IF;
    RETURN NEW;
END $$;
