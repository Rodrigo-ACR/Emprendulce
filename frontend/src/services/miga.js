import { api } from './api.js';

// Miga, la asistente (todas piden sesión).
export const inicioMiga = () => api('/miga/inicio');
export const escribirAMiga = (texto) => api('/miga/mensaje', { metodo: 'POST', cuerpo: { texto } });
export const nuevaConversacion = () => api('/miga/contexto', { metodo: 'DELETE' });
