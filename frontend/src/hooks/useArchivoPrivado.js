import { useEffect, useState } from 'react';
import { descargarPrivado } from '../services/api.js';

/**
 * Muestra un archivo privado del servicio de Archivos (solo el admin los puede ver).
 * Recibe la ruta guardada en la postulación (/api/archivos/postulaciones/...) y devuelve
 * una dirección local (blob:) que sí se puede poner en una <img> o abrir en otra pestaña.
 */
export function useArchivoPrivado(ruta) {
  const [url, setUrl] = useState(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    if (!ruta) return undefined;
    let vivo = true;
    let local = null;
    // La ruta pública de la postulante se lee por la ruta del admin
    descargarPrivado(ruta.replace('/api/archivos/postulaciones/', '/api/archivos/admin/postulaciones/'))
      .then((blob) => { if (vivo) { local = URL.createObjectURL(blob); setUrl(local); } })
      .catch(() => vivo && setError(true));
    // Al salir, libera la memoria de la dirección local
    return () => { vivo = false; if (local) URL.revokeObjectURL(local); };
  }, [ruta]);

  return { url, error };
}
