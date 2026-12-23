import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { useSesion } from './useSesion.jsx';
import { idsFavoritos, agregarFavorito, quitarFavorito } from '../services/catalogo.js';

/*
 * Favoritos de la persona, compartidos por toda la web (para pintar los corazones en cualquier tarjeta).
 * - Al iniciar sesión se piden los ids una vez; al cerrar sesión se vacían.
 * - Cambiar un corazón se ve al tiro (sin esperar al servidor); si el servidor dice que no, vuelve atrás.
 * - Sin sesión, tocar un corazón lleva a Ingresar (y después vuelve a la misma página).
 */
const Ctx = createContext(null);

export function ProveedorFavoritos({ children }) {
  const { usuario } = useSesion();
  const ir = useNavigate();
  const donde = useLocation();
  const [ids, setIds] = useState(() => new Set());
  const [aviso, setAviso] = useState(null);

  // 1. Carga los ids cuando hay sesión (y los borra al salir)
  useEffect(() => {
    if (!usuario) { setIds(new Set()); return; }
    let vivo = true;
    idsFavoritos().then((l) => { if (vivo) setIds(new Set(l)); }).catch(() => {});
    return () => { vivo = false; };
  }, [usuario]);

  // 2. Marca o desmarca un producto
  const cambiar = useCallback(async (id) => {
    if (!usuario) { ir(`/ingresar?volver=${encodeURIComponent(donde.pathname)}`); return; }
    const era = ids.has(id);
    setIds((s) => { const n = new Set(s); if (era) n.delete(id); else n.add(id); return n; });
    try {
      if (era) await quitarFavorito(id); else await agregarFavorito(id);
      setAviso(null);
    } catch (e) {
      setIds((s) => { const n = new Set(s); if (era) n.add(id); else n.delete(id); return n; });   // vuelve como estaba
      setAviso(e.message);
    }
  }, [usuario, ids, ir, donde.pathname]);

  const valor = useMemo(() => ({ ids, esFavorito: (id) => ids.has(id), cambiar, aviso }), [ids, cambiar, aviso]);
  return <Ctx.Provider value={valor}>{children}</Ctx.Provider>;
}

/** Usa los favoritos. Fuera del proveedor (por ejemplo en pruebas) devuelve uno vacío que no hace nada. */
export function useFavoritos() {
  return useContext(Ctx) || { ids: new Set(), esFavorito: () => false, cambiar: () => {}, aviso: null };
}
