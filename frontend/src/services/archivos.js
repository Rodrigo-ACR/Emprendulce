import { subirArchivo, api } from './api.js';

// Fotos de productos y de la pastelería (el servicio de Archivos). Todas piden sesión de pastelería.
export const subirFotoProducto = (id, webp) => subirArchivo(`/archivos/panel/productos/${encodeURIComponent(id)}`, webp);
export const quitarFotoProducto = (id) => api(`/archivos/panel/productos/${encodeURIComponent(id)}`, { metodo: 'DELETE' });
// tipo: 'chef' o 'local'
export const subirFotoPasteleria = (tipo, webp) => subirArchivo(`/archivos/panel/pastelerias/${tipo}`, webp);
export const quitarFotoPasteleria = (tipo) => api(`/archivos/panel/pastelerias/${tipo}`, { metodo: 'DELETE' });

// Imagen del banner de la portada. Verla es público; cambiarla o quitarla es solo del admin.
export const verPortada = () => api('/archivos/sitio/portada');
export const subirPortada = (webp) => subirArchivo('/archivos/admin/portada', webp);
export const quitarPortada = () => api('/archivos/admin/portada', { metodo: 'DELETE' });
export const ajustarPortada = (ajuste) => api('/archivos/admin/portada/ajuste', { metodo: 'PUT', cuerpo: ajuste });
