/* =====================================================================
   EMPRENDULCE, archivo 20: datos de la cuenta ("Mis datos" en la web)
   - usuarios.rut: el RUT de la clienta (opcional). Mismo formato que el de las pastelerías: 12345678-9.
     Un RUT solo puede estar en una cuenta.
   - direcciones.eliminado_en: al borrar una dirección se esconde en vez de borrarse,
     porque puede estar en pedidos antiguos (y esos pedidos tienen que seguir mostrando a dónde se mandaron).
   - Solo una dirección principal por persona.
   Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- RUT de la cuenta (opcional)
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS rut VARCHAR(12);
-- Formato y único: solo si todavía no se corrió el archivo 27 (desde ahí el RUT va cifrado y lo único es su huella)
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_name = 'usuarios' AND column_name = 'rut_huella') THEN
        IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'usuarios_rut_formato') THEN
            ALTER TABLE usuarios ADD CONSTRAINT usuarios_rut_formato CHECK (rut IS NULL OR rut ~ '^[0-9]{7,8}-[0-9K]$');
        END IF;
        CREATE UNIQUE INDEX IF NOT EXISTS usuarios_rut_unico ON usuarios (rut) WHERE rut IS NOT NULL;
    END IF;
END $$;

-- Direcciones escondidas en vez de borradas
ALTER TABLE direcciones ADD COLUMN IF NOT EXISTS eliminado_en TIMESTAMPTZ;

-- Si alguien quedó con más de una principal, deja solo la más nueva
UPDATE direcciones d SET principal = FALSE
WHERE principal AND eliminado_en IS NULL
  AND EXISTS (SELECT 1 FROM direcciones o WHERE o.usuario_id = d.usuario_id AND o.principal AND o.eliminado_en IS NULL
              AND (o.creado_en, o.id) > (d.creado_en, d.id));
CREATE UNIQUE INDEX IF NOT EXISTS direcciones_una_principal ON direcciones (usuario_id) WHERE principal AND eliminado_en IS NULL;

-- Permisos: Usuarios es el dueño de las direcciones (las lee, crea, edita y esconde)
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_usuarios') THEN
        GRANT SELECT, INSERT, UPDATE ON direcciones TO ed_usuarios;
    END IF;
END $$;
