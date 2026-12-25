/* =====================================================================
   15. Cada usuaria sabe cuál es su pastelería (paso 1 de la separación por servicio)
   Así Usuarios puede decir quién llama (rol y pastelería) sin leer la tabla de pastelerías,
   que pasará a ser del microservicio Tiendas.
   No lleva llave foránea a propósito: cuando cada servicio tenga su base, las tablas
   estarán en bases distintas y la relación se mantiene con eventos de Kafka.
   Se puede correr sobre una base que ya existe.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)
SET client_min_messages = warning;

ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS pasteleria_id UUID;

-- Las pastelerías que ya existen quedan anotadas en su dueña
UPDATE usuarios u SET pasteleria_id = pa.id
FROM pastelerias pa
WHERE pa.usuario_id = u.id AND u.pasteleria_id IS DISTINCT FROM pa.id;
