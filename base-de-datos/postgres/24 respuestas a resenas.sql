/* =====================================================================
   EMPRENDULCE, archivo 24: la pastelería responde las reseñas
   - La respuesta ya existía (resenas.respuesta); se agrega cuándo se respondió.
   - Catálogo puede escribir solo la respuesta y su fecha (nada más de la reseña).
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

ALTER TABLE resenas ADD COLUMN IF NOT EXISTS respondida_en TIMESTAMPTZ;

-- Para listar rápido las que faltan por responder de cada pastelería
CREATE INDEX IF NOT EXISTS resenas_sin_respuesta ON resenas (pasteleria_id, creado_en DESC)
    WHERE estado = 'publicada' AND respuesta IS NULL;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_catalogo') THEN
        GRANT UPDATE (respuesta, respondida_en) ON resenas TO ed_catalogo;
    END IF;
END $$;
