/* =====================================================================
   EMPRENDULCE, archivo 23: perfil de la pastelería y días cerrados
   - Contacto público opcional: Instagram y WhatsApp.
   - Pausar la tienda: deja de recibir pedidos (con un mensaje para las clientas).
   - Días cerrados: vacaciones o feriados (de una fecha a otra); ese día no se pueden pedir cosas.
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO catalogo, emprendulce, usuarios, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- 1. Columnas nuevas de la pastelería
ALTER TABLE pastelerias ADD COLUMN IF NOT EXISTS instagram     VARCHAR(30);
ALTER TABLE pastelerias ADD COLUMN IF NOT EXISTS whatsapp      VARCHAR(12);
ALTER TABLE pastelerias ADD COLUMN IF NOT EXISTS pausada       BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE pastelerias ADD COLUMN IF NOT EXISTS mensaje_pausa VARCHAR(120);

-- Solo formas válidas (el servicio ya revisa, esto es la segunda barrera)
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'instagram_formato') THEN
        ALTER TABLE pastelerias ADD CONSTRAINT instagram_formato CHECK (instagram IS NULL OR instagram ~ '^[A-Za-z0-9._]{1,30}$');
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'whatsapp_formato') THEN
        ALTER TABLE pastelerias ADD CONSTRAINT whatsapp_formato CHECK (whatsapp IS NULL OR whatsapp ~ '^\+569[0-9]{8}$');
    END IF;
END $$;

-- 2. Días cerrados (de "desde" a "hasta", ambos incluidos; máximo 60 días seguidos)
CREATE TABLE IF NOT EXISTS dias_cerrados (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pasteleria_id  UUID NOT NULL REFERENCES pastelerias(id) ON DELETE CASCADE,
    desde          DATE NOT NULL,
    hasta          DATE NOT NULL,
    motivo         VARCHAR(80),
    creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT dias_cerrados_rango CHECK (hasta >= desde AND hasta - desde <= 60)
);
CREATE INDEX IF NOT EXISTS dias_cerrados_pasteleria ON dias_cerrados (pasteleria_id, hasta);

-- 3. Permisos: Catálogo edita el perfil y los días; Pedidos los lee para no aceptar pedidos esos días
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_catalogo') THEN
        GRANT UPDATE (instagram, whatsapp, pausada, mensaje_pausa) ON pastelerias TO ed_catalogo;
        GRANT SELECT, INSERT, DELETE ON dias_cerrados TO ed_catalogo;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_pedidos') THEN
        GRANT SELECT ON dias_cerrados TO ed_pedidos;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_miga') THEN
        GRANT SELECT ON dias_cerrados TO ed_miga;
    END IF;
END $$;
