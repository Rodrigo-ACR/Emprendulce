/* =====================================================================
   09. Postulaciones completas
   Lo que el formulario "Postula tu pastelería" pide y la tabla no tenía:
   teléfono, dirección, fotos de productos y foto en el local.
   Los archivos se guardan privados (solo el admin los ve) en Archivos.
   Se puede correr sobre una base que ya existe: no borra nada.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

-- Esta parte agrega las columnas (si ya existen, no hace nada)
ALTER TABLE postulaciones ADD COLUMN IF NOT EXISTS telefono   VARCHAR(15);
ALTER TABLE postulaciones ADD COLUMN IF NOT EXISTS direccion  VARCHAR(160);
ALTER TABLE postulaciones ADD COLUMN IF NOT EXISTS fotos      JSONB NOT NULL DEFAULT '[]';   -- rutas de las fotos de productos
ALTER TABLE postulaciones ADD COLUMN IF NOT EXISTS foto_local VARCHAR(300);                  -- foto de la dueña en su local

-- Esta parte revisa los datos nuevos
ALTER TABLE postulaciones DROP CONSTRAINT IF EXISTS postulacion_telefono_valido;
ALTER TABLE postulaciones ADD CONSTRAINT postulacion_telefono_valido CHECK (telefono IS NULL OR telefono ~ '^\+?[0-9]{8,14}$');
ALTER TABLE postulaciones DROP CONSTRAINT IF EXISTS postulacion_fotos_lista;
ALTER TABLE postulaciones ADD CONSTRAINT postulacion_fotos_lista CHECK (jsonb_typeof(fotos) = 'array' AND jsonb_array_length(fotos) <= 5);

-- La ruta de la resolución ya no apunta a MinIO, sino al servicio de Archivos
COMMENT ON COLUMN postulaciones.resolucion_sanitaria IS 'Ruta del archivo privado en el servicio de Archivos (PDF o foto)';

-- Solo una postulación abierta por persona (recibida o en revisión)
CREATE UNIQUE INDEX IF NOT EXISTS postulaciones_una_abierta ON postulaciones (usuario_id) WHERE estado IN ('recibida', 'en_revision');
