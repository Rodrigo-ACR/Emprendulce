import { useCallback, useEffect, useState } from 'react';
import { resumenPanel } from '../services/pedidos.js';
import { avisosPanel } from '../services/catalogo.js';

/**
 * Avisos y resumen del panel de la pastelería, juntos.
 * - Pide el resumen de Pedidos y los avisos de Catálogo a la vez.
 * - Se actualiza solo cada 60 segundos (y al llamar recargar), solo si activo es true.
 * Si uno falla, el otro igual se muestra (el que falló queda en null).
 */
export function useAvisosPanel(activo) {
  const [resumen, setResumen] = useState(null);
  const [avisos, setAvisos] = useState(null);

  // 1. Pide los dos (cada uno por su lado, para que un error no bote al otro)
  const recargar = useCallback(async () => {
    if (!activo) return;
    const [r, a] = await Promise.allSettled([resumenPanel(), avisosPanel()]);
    if (r.status === 'fulfilled') setResumen(r.value);
    if (a.status === 'fulfilled') setAvisos(a.value);
  }, [activo]);

  // 2. Al entrar y cada 60 segundos
  useEffect(() => {
    if (!activo) return undefined;
    recargar();
    const t = setInterval(recargar, 60000);
    return () => clearInterval(t);
  }, [activo, recargar]);

  return { resumen, avisos, recargar };
}
