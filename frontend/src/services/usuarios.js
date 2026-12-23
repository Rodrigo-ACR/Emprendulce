import { api } from './api.js';

// "Mis datos" de la cuenta: nombre, RUT, celular (el correo solo se muestra) y las direcciones guardadas.
// Todo pide sesión con la verificación en dos pasos al día; el servidor solo deja ver y cambiar lo propio.
export const misDatos = () => api('/usuarios/yo/datos');
export const guardarMisDatos = (datos) => api('/usuarios/yo/datos', { metodo: 'PUT', cuerpo: datos });

// Cambia el avatar y sus colores ({ "#ORIGINAL": "#NUEVO" }); el servidor revisa que todo sea válido
export const cambiarAvatar = (avatar, colores = {}) => api('/usuarios/yo/avatar', { metodo: 'PUT', cuerpo: { avatar, colores } });

export const misDireccionesGuardadas = () => api('/usuarios/yo/direcciones');
export const agregarDireccion = (d) => api('/usuarios/yo/direcciones', { metodo: 'POST', cuerpo: d });
export const editarDireccion = (id, d) => api(`/usuarios/yo/direcciones/${encodeURIComponent(id)}`, { metodo: 'PUT', cuerpo: d });
export const direccionPrincipal = (id) => api(`/usuarios/yo/direcciones/${encodeURIComponent(id)}/principal`, { metodo: 'PATCH' });
export const borrarDireccion = (id) => api(`/usuarios/yo/direcciones/${encodeURIComponent(id)}`, { metodo: 'DELETE' });
