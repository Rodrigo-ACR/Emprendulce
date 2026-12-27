/* =====================================================================
   EMPRENDULCE, archivo 27: datos personales cifrados
   RUT, teléfonos y direcciones de las clientas se guardan cifrados (AES-256-GCM) por los servicios.
   La base nunca ve la clave: solo guarda el texto cifrado ("v1:...").
   - Las columnas pasan a TEXT (lo cifrado es más largo que el dato).
   - Las reglas de formato del RUT y el teléfono se quitan de la base (ya no puede leerlos):
     las revisan los servicios antes de cifrar.
   - Para que no se repita un RUT se guarda su "huella" (HMAC-SHA256 con otra clave): se puede
     comparar y poner único, pero no se puede volver al RUT.
   Los datos que ya estaban sin cifrar los cifra cada servicio al partir (Usuarios y Postulaciones).
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- 1. Quitar reglas que miran el contenido (con el dato cifrado ya no sirven)
ALTER TABLE usuarios      DROP CONSTRAINT IF EXISTS usuarios_rut_formato;
ALTER TABLE usuarios      DROP CONSTRAINT IF EXISTS telefono_valido;
ALTER TABLE pastelerias   DROP CONSTRAINT IF EXISTS rut_formato;
ALTER TABLE pastelerias   DROP CONSTRAINT IF EXISTS pastelerias_rut_key;
ALTER TABLE postulaciones DROP CONSTRAINT IF EXISTS rut_formato;
ALTER TABLE postulaciones DROP CONSTRAINT IF EXISTS postulacion_telefono_valido;
DROP INDEX IF EXISTS usuarios_rut_unico;

-- 2. Columnas más largas
ALTER TABLE usuarios      ALTER COLUMN rut TYPE TEXT, ALTER COLUMN telefono TYPE TEXT;
ALTER TABLE pastelerias   ALTER COLUMN rut TYPE TEXT;
ALTER TABLE postulaciones ALTER COLUMN rut TYPE TEXT, ALTER COLUMN telefono TYPE TEXT;
ALTER TABLE direcciones   ALTER COLUMN calle TYPE TEXT, ALTER COLUMN numero TYPE TEXT,
                          ALTER COLUMN depto TYPE TEXT, ALTER COLUMN referencia TYPE TEXT;

-- 3. Huellas del RUT (64 letras hexadecimales) y sus índices
ALTER TABLE usuarios      ADD COLUMN IF NOT EXISTS rut_huella VARCHAR(64);
ALTER TABLE pastelerias   ADD COLUMN IF NOT EXISTS rut_huella VARCHAR(64);
ALTER TABLE postulaciones ADD COLUMN IF NOT EXISTS rut_huella VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS usuarios_rut_huella_unica    ON usuarios (rut_huella) WHERE rut_huella IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS pastelerias_rut_huella_unica ON pastelerias (rut_huella) WHERE rut_huella IS NOT NULL;
CREATE INDEX        IF NOT EXISTS postulaciones_rut_huella     ON postulaciones (rut_huella);

-- 4. Permisos: Postulaciones cifra el RUT de las pastelerías que ya estaban (y lo copia al aprobar)
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_postulaciones') THEN
        GRANT UPDATE (rut, rut_huella) ON pastelerias TO ed_postulaciones;
    END IF;
END $$;
