/* =====================================================================
   EMPRENDULCE, archivo 21: hasta 5 fotos por producto
   - La foto principal sigue en productos.foto (es la de las tarjetas y la portada del producto).
   - Las demás (hasta 4) van en producto_fotos, con su orden (1 a 4).
   Así lo que ya funcionaba con una foto no cambia, y la galería suma las demás.
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO archivos, emprendulce, usuarios, catalogo, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

CREATE TABLE IF NOT EXISTS producto_fotos (
    id           UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    producto_id  UUID NOT NULL REFERENCES productos(id) ON DELETE CASCADE,
    foto         VARCHAR(300) NOT NULL,                 -- dirección del .webp que entrega el servicio de Archivos
    orden        SMALLINT NOT NULL CHECK (orden BETWEEN 1 AND 4),
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Un lugar por foto. Se revisa al final de la transacción, así se pueden reordenar sin chocar a mitad de camino.
    CONSTRAINT producto_fotos_lugar UNIQUE (producto_id, orden) DEFERRABLE INITIALLY DEFERRED
);
CREATE INDEX IF NOT EXISTS producto_fotos_producto ON producto_fotos (producto_id, orden);

-- Permisos: Archivos sube, ordena y borra; Catálogo las lee para mostrar la galería
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_archivos') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON producto_fotos TO ed_archivos;
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_catalogo') THEN
        GRANT SELECT ON producto_fotos TO ed_catalogo;
    END IF;
END $$;
