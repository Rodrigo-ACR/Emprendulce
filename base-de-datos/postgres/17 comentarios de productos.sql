/* =====================================================================
   EMPRENDULCE, archivo 17: comentarios de prueba en los productos (opcional)
   - 6 clientas y clientes de prueba, para que los comentarios tengan nombres distintos.
   - De 2 a 4 reseñas por producto, con textos según el tipo de producto.
   Solo agrega comentarios a los productos que todavía no tienen ninguno,
   así que se puede correr más de una vez sin repetir nada.
   Correr después del 16 (o del 07). No correr en producción.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;   -- vale antes y después del archivo 30 (un esquema por servicio)

-- ---------- Clientas y clientes de prueba ----------
-- Cuentas solo para los comentarios: no tienen cuenta en Firebase, así que no pueden iniciar sesión.
INSERT INTO usuarios (id, firebase_uid, rol, nombre, correo, telefono) VALUES
 ('00000000-0000-0000-0000-000000000201', 'demo-valentina-201', 'cliente', 'Valentina Pérez',  'valentina.demo@emprendulce.cl', '+56920000201'),
 ('00000000-0000-0000-0000-000000000202', 'demo-martina-202',   'cliente', 'Martina González', 'martina.demo@emprendulce.cl',   '+56920000202'),
 ('00000000-0000-0000-0000-000000000203', 'demo-benjamin-203',  'cliente', 'Benjamín Silva',   'benjamin.demo@emprendulce.cl',  '+56920000203'),
 ('00000000-0000-0000-0000-000000000204', 'demo-josefa-204',    'cliente', 'Josefa Morales',   'josefa.demo@emprendulce.cl',    '+56920000204'),
 ('00000000-0000-0000-0000-000000000205', 'demo-matias-205',    'cliente', 'Matías Contreras', 'matias.demo@emprendulce.cl',    '+56920000205'),
 ('00000000-0000-0000-0000-000000000206', 'demo-catalina-206',  'cliente', 'Catalina Núñez',   'catalina.demo@emprendulce.cl',  '+56920000206')
ON CONFLICT (id) DO NOTHING;

-- ---------- Comentarios ----------
-- Esta parte recorre cada producto visible sin comentarios y le crea entre 2 y 4.
-- Como solo se reseña lo entregado, por cada comentario se crea un pedido entregado de esa clienta.
-- Las estrellas y los textos salen de listas fijas según la categoría, mezclados con el número del producto
-- (así cada producto tiene comentarios distintos, pero el resultado es siempre el mismo).
DO $$
DECLARE
    pr RECORD;
    n INT;            -- número del producto en la vuelta (para variar)
    i INT;
    cuantos INT;
    clienta UUID;
    ped UUID;
    estrellas INT;
    texto TEXT;
    hace INTERVAL;
    clientas UUID[] := ARRAY[
        '00000000-0000-0000-0000-000000000201', '00000000-0000-0000-0000-000000000202',
        '00000000-0000-0000-0000-000000000203', '00000000-0000-0000-0000-000000000204',
        '00000000-0000-0000-0000-000000000205', '00000000-0000-0000-0000-000000000206']::uuid[];
    notas INT[] := ARRAY[5, 5, 4, 5, 3, 5, 4, 5, 4, 5, 2, 5];
    -- Textos por tipo de producto (la parte que habla del producto)
    t_tortas TEXT[] := ARRAY[
        'La torta llegó perfecta, húmeda y nada empalagosa. Todos en el cumpleaños pidieron repetir.',
        'Muy rica y bien decorada, tal como la pedí. El bizcocho estaba suavecito.',
        'Buena torta, aunque la crema estaba un poco dulce para mi gusto.',
        'La pedimos para la once del domingo y no sobró nada.'];
    t_pasteles TEXT[] := ARRAY[
        'Fresco y con mucho sabor, se nota que es casero.',
        'La masa crocante y el relleno justo. Volvería a pedirlo.',
        'Estaba rico, pero la porción me pareció chica para el precio.',
        'Ideal para compartir, llegó muy bien presentado.'];
    t_cupcakes TEXT[] := ARRAY[
        'Los cupcakes venían preciosos y súper esponjosos. A los niños les encantaron.',
        'La crema estaba riquísima y no muy dulce.',
        'Lindos, aunque uno llegó un poco aplastado.',
        'Perfectos para el cumpleaños de la oficina.'];
    t_galletas TEXT[] := ARRAY[
        'Crujientes por fuera y suaves por dentro, tal cual.',
        'Se acabaron en un día, muy ricas con café.',
        'Buenas, pero esperaba que vinieran más en el pack.',
        'Recién horneadas, se nota la diferencia.'];
    t_kuchen TEXT[] := ARRAY[
        'Sabor a kuchen del sur de verdad, con harta fruta.',
        'La masa muy rica y la fruta fresca. Recomendado.',
        'Rico, aunque un poco seco en los bordes.',
        'Me recordó a los de mi abuela. Lo vuelvo a pedir.'];
    t_veganos TEXT[] := ARRAY[
        'Nadie se dio cuenta de que era vegano, quedó perfecto.',
        'Por fin algo rico que puedo comer sin problema. Gracias.',
        'Muy bueno, aunque la textura es distinta a la tradicional.',
        'Riquísimo y se nota que usan buenos ingredientes.'];
    textos TEXT[];
BEGIN
    n := 0;
    FOR pr IN
        SELECT p.id, p.pasteleria_id, c.slug categoria
        FROM productos p JOIN categorias c ON c.id = p.categoria_id
        JOIN pastelerias pa ON pa.id = p.pasteleria_id AND pa.estado = 'activa'
        WHERE p.visible AND p.eliminado_en IS NULL
          AND NOT EXISTS (SELECT 1 FROM resenas r WHERE r.producto_id = p.id)
        ORDER BY pa.nombre, p.nombre
    LOOP
        n := n + 1;
        textos := CASE pr.categoria
            WHEN 'tortas' THEN t_tortas WHEN 'pasteles' THEN t_pasteles WHEN 'cupcakes' THEN t_cupcakes
            WHEN 'galletas' THEN t_galletas WHEN 'kuchen' THEN t_kuchen ELSE t_veganos END;
        cuantos := 2 + (n % 3);                                  -- 2, 3 o 4 comentarios
        FOR i IN 1 .. cuantos LOOP
            clienta := clientas[1 + ((n + i) % 6)];
            estrellas := notas[1 + ((n * 3 + i) % 12)];
            -- El texto va según la nota: con 2 o 3 estrellas, el comentario con un "pero"
            texto := CASE WHEN estrellas <= 3 THEN textos[3] ELSE textos[1 + ((n + i * 2) % 4)] END;
            IF texto = textos[3] AND estrellas > 3 THEN texto := textos[1]; END IF;
            hace := ((n + i * 5) % 40 + 1 || ' days')::interval;  -- repartidos en los últimos 40 días
            INSERT INTO pedidos (clienta_id, pasteleria_id, tipo_entrega, entrega_programada, estado)
            VALUES (clienta, pr.pasteleria_id, 'retiro', now() - hace, 'entregado')
            RETURNING id INTO ped;
            INSERT INTO resenas (pedido_id, clienta_id, pasteleria_id, producto_id, estrellas, texto, creado_en)
            VALUES (ped, clienta, pr.pasteleria_id, pr.id, estrellas, texto, now() - hace);
        END LOOP;
    END LOOP;
    RAISE NOTICE 'Comentarios listos: % productos recibieron comentarios.', n;
END $$;
