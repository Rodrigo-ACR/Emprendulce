import { auth } from './firebase.js';

// Todas las llamadas al BFF pasan por aquí.
// - Agrega el token de Firebase (se renueva solo cuando vence).
// - Corta la petición si demora más de 15 segundos.
// - Nunca guarda tokens en localStorage.
const BASE = '/api';

// Error que trae el mensaje del servidor y el número de estado (401, 404, 409...).
export class ErrorApi extends Error {
  constructor(mensaje, estado, datos) {
    super(mensaje);
    this.estado = estado;
    this.datos = datos;
  }
}

// Llama al BFF. Ejemplo: api('/usuarios/yo') o api('/usuarios/registro', { metodo: 'POST', cuerpo: {...} }).
export async function api(ruta, { metodo = 'GET', cuerpo, sinToken = false } = {}) {
  // 1. Arma las cabeceras: siempre JSON, y el token de Firebase si hay sesión.
  const cabeceras = { Accept: 'application/json' };
  if (cuerpo !== undefined) cabeceras['Content-Type'] = 'application/json';

  if (!sinToken && auth?.currentUser) {
    cabeceras.Authorization = `Bearer ${await auth.currentUser.getIdToken()}`;
  }

  // 2. Si la respuesta demora más de 15 segundos, se corta.
  const control = new AbortController();
  const corte = setTimeout(() => control.abort(), 15000);
  try {
    const r = await fetch(BASE + ruta, {
      method: metodo,
      headers: cabeceras,
      body: cuerpo !== undefined ? JSON.stringify(cuerpo) : undefined,
      credentials: 'same-origin',
      signal: control.signal,
    });
    // 3. Lee la respuesta. Si el servidor respondió con error, lanza ErrorApi con su mensaje.
    const datos = r.status === 204 ? null : await r.json().catch(() => null);
    if (!r.ok) throw new ErrorApi(datos?.mensaje || 'Algo salió mal. Intenta de nuevo.', r.status, datos);
    return datos;
  } catch (e) {
    if (e.name === 'AbortError') throw new ErrorApi('El servidor está demorando. Intenta de nuevo.', 0);
    throw e;
  } finally {
    clearTimeout(corte);
  }
}

/**
 * Sube un archivo al BFF como formulario multipart (por defecto en el campo "foto").
 * Usa PUT (cambiar) salvo que se pida POST (agregar, como una foto más a la galería).
 * Usa el mismo token y el mismo manejo de errores que api(). Espera hasta 30 segundos.
 */
export async function subirArchivo(ruta, archivo, campo = 'foto', nombre = 'foto.webp', metodo = 'PUT') {
  // 1. El navegador arma solo la cabecera Content-Type del formulario (con su separador)
  const cabeceras = { Accept: 'application/json' };
  if (auth?.currentUser) cabeceras.Authorization = `Bearer ${await auth.currentUser.getIdToken()}`;
  const formulario = new FormData();
  formulario.append(campo, archivo, nombre);

  // 2. Lo envía, cortando si demora más de 30 segundos
  const control = new AbortController();
  const corte = setTimeout(() => control.abort(), 30000);
  try {
    const r = await fetch(BASE + ruta, { method: metodo, headers: cabeceras, body: formulario, credentials: 'same-origin', signal: control.signal });
    // 3. Lee la respuesta o lanza el error con el mensaje del servidor
    const datos = await r.json().catch(() => null);
    if (r.status === 413) throw new ErrorApi('La foto es demasiado pesada.', 413);
    if (!r.ok) throw new ErrorApi(datos?.mensaje || 'No pudimos subir la foto. Intenta de nuevo.', r.status, datos);
    return datos;
  } catch (e) {
    if (e.name === 'AbortError') throw new ErrorApi('La subida está demorando. Revisa tu conexión e intenta de nuevo.', 0);
    throw e;
  } finally {
    clearTimeout(corte);
  }
}

/**
 * Descarga un archivo privado (por ejemplo, un documento de una postulación que solo ve el admin).
 * Una etiqueta <img> no puede mandar el token, así que se pide con fetch y se devuelve como Blob.
 */
export async function descargarPrivado(ruta) {
  const cabeceras = {};
  if (auth?.currentUser) cabeceras.Authorization = `Bearer ${await auth.currentUser.getIdToken()}`;
  const r = await fetch(ruta, { headers: cabeceras, credentials: 'same-origin' });
  if (!r.ok) throw new ErrorApi('No se pudo abrir el archivo.', r.status);
  return r.blob();
}
