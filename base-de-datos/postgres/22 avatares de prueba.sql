/* =====================================================================
   EMPRENDULCE, archivo 22: avatares para las cuentas de prueba (opcional)
   Le da a cada cuenta de prueba su ícono de perfil (de assets/svg/svg-avatares):
   clientas de los comentarios, dueñas y dueños de las pastelerías, y el admin.
   Solo cambia las cuentas que todavía tienen el avatar de siempre (usuario-11),
   así no pisa uno que alguien ya eligió desde "Mis datos". Se puede correr más de una vez.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- Esta parte junta, por cada cuenta, el avatar que le toca
WITH elegidos(firebase_uid, avatar) AS (VALUES
    -- Admin
    ('fb-admin-001', 'admin'),
    -- Clientas y clientes de prueba
    ('fb-camila-003', 'usuario-15'), ('fb-andrea-004', 'usuario-04'),
    ('demo-valentina-201', 'usuario-19'), ('demo-martina-202', 'usuario-12'), ('demo-benjamin-203', 'usuario-03'),
    ('demo-josefa-204', 'usuario-20'), ('demo-matias-205', 'usuario-18'), ('demo-catalina-206', 'usuario-16'),
    -- Dueñas y dueños de las pastelerías
    ('fb-rosa-002', 'chef-mujer'), ('fb-lila-005', 'usuario-09'), ('fb-tomas-006', 'chef-hombre'), ('fb-sofi-007', 'usuario-10'),
    ('demo-carmen-108', 'chef-mujer'), ('demo-javiera-109', 'usuario-17'), ('demo-pedro-110', 'chef-hombre'),
    ('demo-fernanda-111', 'usuario-02'), ('demo-ana-112', 'usuario-08'), ('demo-diego-113', 'usuario-06'),
    ('demo-camila-114', 'usuario-14'), ('demo-isidora-115', 'usuario-11')
)
UPDATE usuarios u
SET avatar = jsonb_set(coalesce(u.avatar, '{}'::jsonb), '{avatar}', to_jsonb(e.avatar)), actualizado_en = now()
FROM elegidos e
WHERE u.firebase_uid = e.firebase_uid
  AND coalesce(u.avatar->>'avatar', 'usuario-11') = 'usuario-11';

-- La dueña de Pastel Suggar (Mari), si existe: chef con gorro
UPDATE usuarios u
SET avatar = jsonb_set(coalesce(u.avatar, '{}'::jsonb), '{avatar}', '"chef-mujer"'), actualizado_en = now()
FROM pastelerias p
WHERE p.usuario_id = u.id AND (p.nombre ILIKE '%sug%r%' OR p.slug ILIKE '%sug%r%')
  AND coalesce(u.avatar->>'avatar', 'usuario-11') = 'usuario-11';
