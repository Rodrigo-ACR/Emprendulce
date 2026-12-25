/* =====================================================================
   14. Categoría "Sin gluten"
   Igual que "Veganos", en el buscador muestra todos los productos marcados como sin gluten,
   estén en la categoría que estén. Se puede correr sobre una base que ya existe.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)
SET client_min_messages = warning;

INSERT INTO categorias (nombre, slug, icono)
SELECT 'Sin gluten', 'sin-gluten', 'sin-gluten'
WHERE NOT EXISTS (SELECT 1 FROM categorias WHERE slug = 'sin-gluten');
