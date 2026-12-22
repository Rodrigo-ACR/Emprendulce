import { api } from './api.js';

// Panel del súper admin (servicio de Reportes)
export const resumenAdmin = () => api('/reportes/admin/resumen');
export const comisionesAdmin = (periodo) => api(`/reportes/admin/comisiones?periodo=${encodeURIComponent(periodo)}`);
export const pasteleriasAdmin = (q = '', estado = '') =>
  api(`/reportes/admin/pastelerias?q=${encodeURIComponent(q)}&estado=${encodeURIComponent(estado)}`);
export const cambiarPasteleria = (id, datos) => api(`/reportes/admin/pastelerias/${encodeURIComponent(id)}`, { metodo: 'PATCH', cuerpo: datos });
export const resenasReportadas = () => api('/reportes/admin/resenas');
export const moderarResena = (id, accion) => api(`/reportes/admin/resenas/${encodeURIComponent(id)}`, { metodo: 'PATCH', cuerpo: { accion } });

// Cualquier persona con cuenta
export const motivosReporte = () => api('/reportes/resenas/motivos');
export const reportarResena = (id, motivo) => api(`/reportes/resenas/${encodeURIComponent(id)}/reportar`, { metodo: 'POST', cuerpo: { motivo } });
