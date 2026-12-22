// Direcciones legibles de la tienda, sin ids:
//   pastelería:  /p/dona-rosa
//   producto:    /p/dona-rosa/galletas-de-avena
// Se arman siempre aquí para que todos los enlaces queden iguales.

/** Enlace a la página de una pastelería a partir de su nombre corto (slug). */
export const enlacePasteleria = (slug) => `/p/${encodeURIComponent(slug)}`;

/**
 * Enlace a un producto: necesita el slug del producto y el de su pastelería.
 * Si por algo no viene el slug (un servicio sin actualizar), usa la dirección antigua con id,
 * que busca el producto y redirige a la nueva. Así nunca queda un enlace a ".../undefined".
 */
export const enlaceProducto = (p) => (p.slug && p.pasteleria?.slug
  ? `/p/${encodeURIComponent(p.pasteleria.slug)}/${encodeURIComponent(p.slug)}`
  : `/producto/${encodeURIComponent(p.id)}`);
