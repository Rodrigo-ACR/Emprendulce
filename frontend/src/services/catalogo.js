import { api } from './api.js';

// Todas las llamadas al catálogo. Las públicas no necesitan sesión.

// Quita los filtros vacíos y arma el ?a=1&b=2 de la dirección
function consulta(params = {}) {
  const limpio = Object.entries(params).filter(([, v]) => v !== undefined && v !== null && v !== '' && v !== false);
  return limpio.length ? '?' + new URLSearchParams(limpio).toString() : '';
}

// ----- Público -----
export const categorias = () => api('/catalogo/categorias', { sinToken: true });
export const alergenos = () => api('/catalogo/alergenos', { sinToken: true });
export const buscarProductos = (filtros) => api('/catalogo/productos' + consulta(filtros), { sinToken: true });
// Detalle por id (solo para las direcciones antiguas /producto/<id>, que se redirigen a la nueva)
export const detalleProducto = (id) => api(`/catalogo/productos/${encodeURIComponent(id)}`, { sinToken: true });
// Detalle por la dirección legible: /p/dona-rosa/galletas-de-avena
export const productoPorDireccion = (pasteleria, producto) =>
  api(`/pastelerias/${encodeURIComponent(pasteleria)}/productos/${encodeURIComponent(producto)}`, { sinToken: true });
// Página de producto: otros de la misma pastelería y productos parecidos (por páginas, para "Ver más")
export const masDeLaPasteleria = (id) => api(`/catalogo/productos/${encodeURIComponent(id)}/de-la-pasteleria`, { sinToken: true });
export const productosSimilares = (id, pagina = 0, tamano = 4) =>
  api(`/catalogo/productos/${encodeURIComponent(id)}/similares?pagina=${pagina}&tamano=${tamano}`, { sinToken: true });
export const packsCerca = (punto) => api('/catalogo/packs' + consulta(punto), { sinToken: true });
export const pastelerias = (punto) => api('/pastelerias' + consulta(punto), { sinToken: true });
export const perfilPasteleria = (slug) => api(`/pastelerias/${encodeURIComponent(slug)}`, { sinToken: true });

// ----- Panel de la pastelería (piden sesión con dos pasos) -----
export const misProductos = () => api('/catalogo/panel/productos');
export const leerMiProducto = (id) => api(`/catalogo/panel/productos/${encodeURIComponent(id)}`);
export const crearProducto = (datos) => api('/catalogo/panel/productos', { metodo: 'POST', cuerpo: datos });
export const editarProducto = (id, datos) => api(`/catalogo/panel/productos/${encodeURIComponent(id)}`, { metodo: 'PUT', cuerpo: datos });
export const cambiarVisible = (id, visible) => api(`/catalogo/panel/productos/${encodeURIComponent(id)}/visible`, { metodo: 'PATCH', cuerpo: { visible } });
export const eliminarProducto = (id) => api(`/catalogo/panel/productos/${encodeURIComponent(id)}`, { metodo: 'DELETE' });

// Mi tienda (panel de la pastelería)
export const leerMiTienda = () => api('/catalogo/panel/tienda');
export const guardarMiTienda = (datos) => api('/catalogo/panel/tienda', { metodo: 'PUT', cuerpo: datos });
// Días cerrados (vacaciones, feriados): se agregan y borran al tiro; devuelven la tienda actualizada
export const agregarDiaCerrado = (datos) => api('/catalogo/panel/tienda/cerrados', { metodo: 'POST', cuerpo: datos });
// Reseñas en el panel: listar (filtro 'todas' o 'sin-responder'), responder y quitar la respuesta
export const misResenas = (filtro = 'todas', pagina = 0) => api(`/catalogo/panel/resenas?filtro=${encodeURIComponent(filtro)}&pagina=${pagina}`);
export const responderResena = (id, texto) => api(`/catalogo/panel/resenas/${encodeURIComponent(id)}/respuesta`, { metodo: 'PUT', cuerpo: { texto } });
export const quitarRespuesta = (id) => api(`/catalogo/panel/resenas/${encodeURIComponent(id)}/respuesta`, { metodo: 'DELETE' });
// Avisos del panel: productos sin foto, reseñas sin responder, tienda pausada, perfil incompleto
export const avisosPanel = () => api('/catalogo/panel/avisos');
// Favoritos (el corazón): mis productos guardados, solo los ids (para los corazones), agregar y quitar
export const misFavoritos = () => api('/catalogo/favoritos');
export const idsFavoritos = () => api('/catalogo/favoritos/ids');
export const agregarFavorito = (id) => api(`/catalogo/favoritos/${encodeURIComponent(id)}`, { metodo: 'PUT' });
export const quitarFavorito = (id) => api(`/catalogo/favoritos/${encodeURIComponent(id)}`, { metodo: 'DELETE' });
// Packs sorpresa de mi pastelería, solo para ver (se crean en la app)
export const misPacks = () => api('/catalogo/panel/packs');
export const borrarDiaCerrado = (id) => api(`/catalogo/panel/tienda/cerrados/${encodeURIComponent(id)}`, { metodo: 'DELETE' });
