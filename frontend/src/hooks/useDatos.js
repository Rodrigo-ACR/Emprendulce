import { useCallback, useEffect, useState } from 'react';

// Carga datos de una función async y avisa si está cargando o si falló.
// Uso: const { datos, error, cargando, recargar } = useDatos(() => categorias(), []);
export function useDatos(cargar, dependencias) {
  const [estado, setEstado] = useState({ datos: null, error: null, cargando: true });
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const ejecutar = useCallback(cargar, dependencias);

  // Pide los datos. "vigente" evita guardar una respuesta vieja si las dependencias cambiaron mientras tanto.
  const recargar = useCallback(() => {
    let vigente = true;
    setEstado((e) => ({ ...e, cargando: true, error: null }));
    ejecutar()
      .then((datos) => vigente && setEstado({ datos, error: null, cargando: false }))
      .catch((error) => vigente && setEstado({ datos: null, error, cargando: false }));
    return () => { vigente = false; };
  }, [ejecutar]);

  useEffect(() => recargar(), [recargar]);
  return { ...estado, recargar };
}
