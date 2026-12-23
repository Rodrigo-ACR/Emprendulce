import { subirArchivo, api } from './api.js';

// Fotos de productos y de la pastelería (el servicio de Archivos). Todas piden sesión de pastelería.
export const subirFotoProducto = (id, webp) => subirArchivo(`/archivos/panel/productos/${encodeURIComponent(id)}`, webp);
export const quitarFotoProducto = (id) => api(`/archivos/panel/productos/${encodeURIComponent(id)}`, { metodo: 'DELETE' });
// Galería del producto: la principal (arriba) y hasta 4 fotos más. Cada llamada devuelve la galería al día.
const galeria = (id) => `/archivos/panel/productos/${encodeURIComponent(id)}/fotos`;
export const galeriaProducto = (id) => api(galeria(id));
export const agregarFotoProducto = (id, webp) => subirArchivo(galeria(id), webp, 'foto', 'foto.webp', 'POST');
export const borrarFotoGaleria = (id, fotoId) => api(`${galeria(id)}/${encodeURIComponent(fotoId)}`, { metodo: 'DELETE' });
export const ordenarFotosGaleria = (id, ids) => api(`${galeria(id)}/orden`, { metodo: 'PUT', cuerpo: { ids } });
export const fotoGaleriaAPrincipal = (id, fotoId) => api(`${galeria(id)}/${encodeURIComponent(fotoId)}/principal`, { metodo: 'POST' });
// tipo: 'chef' o 'local'
export const subirFotoPasteleria = (tipo, webp) => subirArchivo(`/archivos/panel/pastelerias/${tipo}`, webp);
export const quitarFotoPasteleria = (tipo) => api(`/archivos/panel/pastelerias/${tipo}`, { metodo: 'DELETE' });

// Imagen del banner de la portada. Verla es público; cambiarla o quitarla es solo del admin.
export const verPortada = () => api('/archivos/sitio/portada');
export const subirPortada = (webp) => subirArchivo('/archivos/admin/portada', webp);
export const quitarPortada = () => api('/archivos/admin/portada', { metodo: 'DELETE' });
export const ajustarPortada = (ajuste) => api('/archivos/admin/portada/ajuste', { metodo: 'PUT', cuerpo: ajuste });

// Banners de la portada (admin). El principal usa las funciones de arriba (portada); el del momento se arma solo.
export const listarBanners = () => api('/archivos/admin/banners');
export const crearBanner = (datos) => api('/archivos/admin/banners', { metodo: 'POST', cuerpo: datos });
export const cambiarBanner = (id, datos) => api(`/archivos/admin/banners/${encodeURIComponent(id)}`, { metodo: 'PUT', cuerpo: datos });
export const fotoBanner = (id, webp) => subirArchivo(`/archivos/admin/banners/${encodeURIComponent(id)}/foto`, webp);
export const borrarBanner = (id) => api(`/archivos/admin/banners/${encodeURIComponent(id)}`, { metodo: 'DELETE' });
export const ordenarBanners = (ids) => api('/archivos/admin/banners/orden', { metodo: 'PUT', cuerpo: { ids } });
