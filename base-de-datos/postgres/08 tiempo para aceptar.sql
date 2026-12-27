/* =====================================================================
   08. Tiempo para aceptar pedidos, elegido por cada pastelería
   Antes eran 15 minutos fijos. Ahora cada pastelería elige entre
   15, 30, 60, 120 o 240 minutos (por ejemplo, si atiende de noche
   o no siempre está en el local). Por defecto quedan 15.
   Se puede correr sobre una base que ya existe: no borra nada.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

-- Esta parte agrega la columna (si ya existe, no hace nada)
ALTER TABLE pastelerias
    ADD COLUMN IF NOT EXISTS minutos_aceptar SMALLINT NOT NULL DEFAULT 15;

-- Esta parte deja solo los tiempos permitidos
ALTER TABLE pastelerias DROP CONSTRAINT IF EXISTS minutos_aceptar_validos;
ALTER TABLE pastelerias
    ADD CONSTRAINT minutos_aceptar_validos CHECK (minutos_aceptar IN (15, 30, 60, 120, 240));

-- Esta parte cambia el trigger: al pagarse, usa el tiempo de la pastelería del pedido
CREATE OR REPLACE FUNCTION tg_estado_pedido() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    minutos SMALLINT;
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.estado = OLD.estado THEN RETURN NEW; END IF;

    -- No se puede revivir un pedido cancelado o entregado
    IF TG_OP = 'UPDATE' AND OLD.estado IN ('entregado', 'cancelado') THEN
        RAISE EXCEPTION 'El pedido % ya está %, no se puede cambiar', OLD.codigo, OLD.estado;
    END IF;

    -- Al pagarse, busca cuánto tiempo eligió la pastelería (15 si no encuentra nada)
    IF NEW.estado = 'pagado' THEN
        SELECT minutos_aceptar INTO minutos FROM pastelerias WHERE id = NEW.pasteleria_id;
        NEW.aceptar_antes := now() + make_interval(mins => COALESCE(minutos, 15));
    END IF;
    RETURN NEW;
END $$;
