/* =====================================================================
   EMPRENDULCE, archivo 26: estados del pedido con motivo y reseñas de las clientas
   - Si la pastelería rechaza un pedido, queda guardado el motivo (lo ve la clienta y le llega por correo).
   - Pedidos puede crear la reseña de un pedido entregado (la escribe la clienta en el seguimiento).
   - El recálculo de estrellas de la pastelería corre con permisos del dueño de la base: así funciona igual
     cuando la reseña la crea Pedidos o la oculta el admin (Reportes), que no pueden cambiar la pastelería.
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- 1. Motivo del rechazo
ALTER TABLE pedidos ADD COLUMN IF NOT EXISTS motivo_rechazo VARCHAR(200);

-- 2. Recalcular estrellas con permisos fijos (solo toca promedio y total de esa pastelería)
CREATE OR REPLACE FUNCTION tg_recalcular_estrellas() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, emprendulce, pg_temp AS $$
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
REVOKE ALL ON FUNCTION tg_recalcular_estrellas() FROM PUBLIC;

-- 3. Permisos: Pedidos crea reseñas (el trigger revisa que el pedido sea de ella y esté entregado)
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_pedidos') THEN
        GRANT INSERT ON resenas TO ed_pedidos;
    END IF;
END $$;
