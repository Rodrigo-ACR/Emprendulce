import { api, subirArchivo } from './api.js';

// Postulaciones de pastelerías (todas piden sesión).
export const miPostulacion = () => api('/postulaciones/mia');
export const postular = (datos) => api('/postulaciones', { metodo: 'POST', cuerpo: datos });

// Sube una foto o la resolución sanitaria (privadas: solo el admin las ve). tipo: producto, local o resolucion.
export const subirArchivoPostulacion = (tipo, archivo) =>
  subirArchivo(`/archivos/postulacion/${tipo}`, archivo, 'archivo', archivo.type === 'application/pdf' ? 'documento.pdf' : 'foto.webp');

// Admin
export const postulacionesAdmin = (revisadas = false) => api(`/postulaciones/admin${revisadas ? '?revisadas=true' : ''}`);
export const decidirPostulacion = (id, datos) => api(`/postulaciones/admin/${encodeURIComponent(id)}`, { metodo: 'PATCH', cuerpo: datos });
