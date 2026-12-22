import { api } from './api.js';

// Rutas propias del BFF: juntan en una sola respuesta lo que una pantalla necesita de varios microservicios.
// Si un microservicio no respondió, su parte viene en null y su nombre en "faltan".
export const portada = () => api('/bff/inicio', { sinToken: true });
export const miCuenta = () => api('/bff/cuenta');
