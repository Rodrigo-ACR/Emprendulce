import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';

// El carrito vive en el navegador de la persona (localStorage), sin datos sensibles.
// Los precios aquí son solo para mostrar: al pagar, el servidor usa los precios guardados en la base.
// Un carrito es de UNA pastelería, porque cada pedido es de una sola.

const CLAVE = 'ed-carrito';
const VACIO = { pasteleria: null, items: [] };
const Contexto = createContext(null);

// Lee el carrito guardado; si no hay o está dañado, parte vacío
function leer() {
  try {
    const c = JSON.parse(localStorage.getItem(CLAVE));
    return c && Array.isArray(c.items) ? c : VACIO;
  } catch {
    return VACIO;
  }
}

export function ProveedorCarrito({ children }) {
  const [carrito, setCarrito] = useState(leer);

  // Cada cambio se guarda (si el navegador no deja guardar, el carrito igual funciona mientras dure la pestaña)
  useEffect(() => {
    try { localStorage.setItem(CLAVE, JSON.stringify(carrito)); } catch { /* sin almacenamiento */ }
  }, [carrito]);

  /**
   * Agrega un producto. Si el carrito tiene productos de otra pastelería, no agrega y avisa
   * con { conflicto: 'Nombre de la otra' } para que la página pregunte si vaciarlo.
   * Si el mismo tamaño ya estaba, suma la cantidad (máximo 20).
   */
  const agregar = useCallback((item, pasteleria, forzar = false) => {
    if (!forzar && carrito.pasteleria && carrito.pasteleria.slug !== pasteleria.slug && carrito.items.length) {
      return { conflicto: carrito.pasteleria.nombre };
    }
    setCarrito((c) => {
      const base = forzar || (c.pasteleria && c.pasteleria.slug !== pasteleria.slug) ? VACIO : c;
      const ya = base.items.find((x) => x.tamanoId === item.tamanoId);
      const items = ya
        ? base.items.map((x) => (x.tamanoId === item.tamanoId ? { ...x, cantidad: Math.min(20, x.cantidad + item.cantidad), textoTorta: item.textoTorta || x.textoTorta } : x))
        : [...base.items, item];
      return { pasteleria, items };
    });
    return { ok: true };
  }, [carrito]);

  // Cambia la cantidad de un tamaño (entre 1 y 20)
  const cambiarCantidad = useCallback((tamanoId, cantidad) => {
    setCarrito((c) => ({ ...c, items: c.items.map((x) => (x.tamanoId === tamanoId ? { ...x, cantidad: Math.max(1, Math.min(20, cantidad)) } : x)) }));
  }, []);

  // Quita un tamaño; si el carrito queda vacío, se olvida la pastelería
  const quitar = useCallback((tamanoId) => {
    setCarrito((c) => {
      const items = c.items.filter((x) => x.tamanoId !== tamanoId);
      return items.length ? { ...c, items } : VACIO;
    });
  }, []);

  const vaciar = useCallback(() => setCarrito(VACIO), []);

  // Totales para mostrar
  const unidades = carrito.items.reduce((s, x) => s + x.cantidad, 0);
  const subtotal = carrito.items.reduce((s, x) => s + x.cantidad * x.precio, 0);
  const anticipo = carrito.items.reduce((m, x) => Math.max(m, x.diasAnticipo || 0), 0);

  const valor = useMemo(() => ({ ...carrito, unidades, subtotal, anticipo, agregar, cambiarCantidad, quitar, vaciar }),
    [carrito, unidades, subtotal, anticipo, agregar, cambiarCantidad, quitar, vaciar]);
  return <Contexto.Provider value={valor}>{children}</Contexto.Provider>;
}

// Para usar el carrito en cualquier componente: const { items, agregar } = useCarrito();
export function useCarrito() {
  const c = useContext(Contexto);
  if (!c) throw new Error('useCarrito se usa dentro de ProveedorCarrito');
  return c;
}
