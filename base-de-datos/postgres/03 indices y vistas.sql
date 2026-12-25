/* =====================================================================
   EMPRENDULCE, archivo 03: índices y vistas
   Los índices hacen rápidas las búsquedas que más se usan.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

-- Solo una dirección principal por usuario
CREATE UNIQUE INDEX una_direccion_principal ON direcciones (usuario_id) WHERE principal;

-- Búsquedas por cercanía (packs cerca de ti, pastelerías del barrio)
CREATE INDEX pastelerias_ubicacion_idx ON pastelerias USING GIST (ubicacion);
CREATE INDEX direcciones_ubicacion_idx ON direcciones USING GIST (ubicacion);

-- Búsqueda por significado para Miga (pgvector, distancia coseno)
CREATE INDEX productos_embedding_idx ON productos USING hnsw (embedding vector_cosine_ops);
CREATE INDEX miga_documentos_embedding_idx ON miga_documentos USING hnsw (embedding vector_cosine_ops);

-- Búsqueda por texto en el buscador de la web
CREATE INDEX productos_texto_idx ON productos USING GIN (to_tsvector('spanish', nombre || ' ' || coalesce(descripcion, '')));

-- Las consultas de todos los días
CREATE INDEX productos_pasteleria_idx  ON productos (pasteleria_id) WHERE eliminado_en IS NULL;
CREATE INDEX pedidos_clienta_idx       ON pedidos (clienta_id, creado_en DESC);
CREATE INDEX pedidos_pasteleria_idx    ON pedidos (pasteleria_id, estado, entrega_programada);
CREATE INDEX pedido_items_pedido_idx   ON pedido_items (pedido_id);
CREATE INDEX pedido_estados_pedido_idx ON pedido_estados (pedido_id, creado_en);
CREATE INDEX resenas_pasteleria_idx    ON resenas (pasteleria_id) WHERE estado = 'publicada';
CREATE INDEX packs_vigentes_idx        ON packs_merma (pasteleria_id, retiro_hasta) WHERE disponibles > 0;
CREATE INDEX postulaciones_estado_idx  ON postulaciones (estado, creado_en);
CREATE INDEX sesiones_usuario_idx      ON sesiones_dispositivo (usuario_id) WHERE cerrada_en IS NULL;
CREATE INDEX auditoria_tabla_idx       ON auditoria (tabla, registro_id);

/* ---------- Vistas ---------- */

-- Color de las estrellas: rojo, amarillo, verde y ultra
CREATE VIEW v_pastelerias_publicas AS
SELECT p.id, p.nombre, p.slug, p.comuna, p.ubicacion, p.verificada, p.nivel, p.tema,
       p.promedio_estrellas, p.total_resenas,
       CASE WHEN p.total_resenas = 0           THEN 'sin_resenas'
            WHEN p.promedio_estrellas >= 4.8   THEN 'ultra'
            WHEN p.promedio_estrellas >= 4.0   THEN 'verde'
            WHEN p.promedio_estrellas >= 3.0   THEN 'amarillo'
            ELSE 'rojo' END AS color_estrellas
FROM pastelerias p
WHERE p.estado = 'activa';

-- Ganancias por día de cada pastelería (pantalla Ganancias de la app)
CREATE VIEW v_ganancias_diarias AS
SELECT pasteleria_id,
       date_trunc('day', creado_en AT TIME ZONE 'America/Santiago')::date AS dia,
       count(*)                     AS pedidos,
       sum(subtotal)                AS ventas,
       sum(subtotal - comision)     AS ganancia
FROM pedidos
WHERE estado NOT IN ('pendiente_pago', 'cancelado')
GROUP BY 1, 2;

-- Packs sorpresa que todavía se pueden reservar
CREATE VIEW v_packs_vigentes AS
SELECT k.*, p.nombre AS pasteleria, p.ubicacion, p.nivel
FROM packs_merma k JOIN pastelerias p ON p.id = k.pasteleria_id
WHERE k.disponibles > 0 AND k.retiro_hasta > now() AND p.estado = 'activa';

/* ---------- Funciones de consulta ---------- */

-- Packs a menos de X km de un punto (correo 09 y pantalla Packs)
CREATE FUNCTION packs_cerca(lat DOUBLE PRECISION, lng DOUBLE PRECISION, km NUMERIC DEFAULT 3)
RETURNS TABLE (pack_id UUID, titulo VARCHAR, pasteleria VARCHAR, precio INTEGER, distancia_km NUMERIC)
LANGUAGE sql STABLE AS $$
    SELECT v.id, v.titulo, v.pasteleria, v.precio,
           round((ST_Distance(v.ubicacion, ST_MakePoint(lng, lat)::geography) / 1000)::numeric, 1)
    FROM v_packs_vigentes v
    WHERE ST_DWithin(v.ubicacion, ST_MakePoint(lng, lat)::geography, km * 1000)
    ORDER BY 5;
$$;

-- Lo que Miga usa para responder: los 5 trozos más parecidos a la pregunta
CREATE FUNCTION miga_buscar(pregunta VECTOR(768), de_pasteleria UUID DEFAULT NULL, cuantos INT DEFAULT 5)
RETURNS TABLE (id UUID, titulo VARCHAR, contenido TEXT, parecido DOUBLE PRECISION)
LANGUAGE sql STABLE AS $$
    SELECT d.id, d.titulo, d.contenido, 1 - (d.embedding <=> pregunta)
    FROM miga_documentos d
    WHERE d.pasteleria_id IS NULL OR d.pasteleria_id = de_pasteleria
    ORDER BY d.embedding <=> pregunta
    LIMIT cuantos;
$$;
