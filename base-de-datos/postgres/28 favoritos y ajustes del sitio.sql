/* =====================================================================
   EMPRENDULCE, archivo 28: favoritos de las clientas y ajustes del sitio en la base
   - Favoritos: Catálogo puede agregar y quitar (la tabla ya existía).
   - sitio_ajustes: los banners de la portada y la imagen principal con su ajuste, que antes
     estaban en archivos .json en el disco del servicio de Archivos. Así se puede subir el proyecto
     a cualquier servidor sin perder la configuración (Archivos copia lo del disco la primera vez).
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO archivos, emprendulce, usuarios, catalogo, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- 1. Ajustes del sitio: una fila por cosa ("banners", "portada"), con su contenido en JSON
CREATE TABLE IF NOT EXISTS sitio_ajustes (
    clave           VARCHAR(40) PRIMARY KEY,
    valor           JSONB NOT NULL,
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT now(),
    actualizado_por UUID REFERENCES usuarios(id)
);

-- 2. Permisos
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_catalogo') THEN
        GRANT INSERT, DELETE ON favoritos TO ed_catalogo;           -- el corazón de cada producto
    END IF;
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_archivos') THEN
        GRANT SELECT, INSERT, UPDATE ON sitio_ajustes TO ed_archivos;
    END IF;
END $$;
