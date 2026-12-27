/* =====================================================================
   34. Aviso antes de que venza un pedido (avisos al celular)
   - pedidos.aviso_vencer_en: cuándo se avisó a la pastelería que le quedaban pocos minutos
     para aceptar el pedido. Así el aviso sale una sola vez por pedido.
   Se puede correr más de una vez.
   ===================================================================== */
ALTER TABLE pedidos.pedidos ADD COLUMN IF NOT EXISTS aviso_vencer_en TIMESTAMPTZ;
COMMENT ON COLUMN pedidos.pedidos.aviso_vencer_en IS 'Cuándo se avisó al celular que quedaban pocos minutos para aceptar (una sola vez)';

-- Los pagados que esperan respuesta se buscan cada minuto: índice chico, solo con esos
CREATE INDEX IF NOT EXISTS pedidos_por_aceptar_idx ON pedidos.pedidos (aceptar_antes) WHERE estado = 'pagado';
