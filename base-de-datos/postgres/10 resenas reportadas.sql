/* =====================================================================
   10. Reseñas reportadas
   Una clienta puede reportar una reseña (ofensiva, publicidad, falsa...).
   El reporte NO la esconde: solo la marca para que el admin decida si
   la oculta o la mantiene. Así nadie puede borrar reseñas reportándolas.
   Se puede correr sobre una base que ya existe: no borra nada.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

ALTER TABLE resenas ADD COLUMN IF NOT EXISTS motivo_reporte VARCHAR(40);
ALTER TABLE resenas ADD COLUMN IF NOT EXISTS reportada_por  UUID REFERENCES usuarios(id);
ALTER TABLE resenas ADD COLUMN IF NOT EXISTS reportada_en   TIMESTAMPTZ;
ALTER TABLE resenas ADD COLUMN IF NOT EXISTS revisada_por   UUID REFERENCES usuarios(id);   -- admin que la revisó

-- Para que la bandeja del admin sea rápida
CREATE INDEX IF NOT EXISTS resenas_reportadas_idx ON resenas (reportada_en) WHERE reportada_en IS NOT NULL;

-- Datos de prueba: dos reseñas reportadas (como las del prototipo), si existen esas reseñas
UPDATE resenas SET motivo_reporte = 'Lenguaje ofensivo', reportada_en = now() - interval '2 hours',
       reportada_por = '00000000-0000-0000-0000-000000000003'
 WHERE id = (SELECT id FROM resenas WHERE estrellas <= 3 ORDER BY creado_en LIMIT 1) AND reportada_en IS NULL;
UPDATE resenas SET motivo_reporte = 'Posible reseña falsa', reportada_en = now() - interval '1 hour',
       reportada_por = '00000000-0000-0000-0000-000000000004'
 WHERE id = (SELECT id FROM resenas WHERE estrellas = 5 ORDER BY creado_en DESC LIMIT 1) AND reportada_en IS NULL;
