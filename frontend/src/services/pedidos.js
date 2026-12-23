import { api } from './api.js';

// Llamadas a Pedidos y pagos (todas piden sesión).
export const crearPedido = (datos) => api('/pedidos', { metodo: 'POST', cuerpo: datos });
export const misPedidos = () => api('/pedidos/mios');
export const misDirecciones = () => api('/pedidos/direcciones');
export const detallePedido = (codigo) => api(`/pedidos/${encodeURIComponent(codigo)}`);
export const iniciarPago = (codigo) => api('/pagos', { metodo: 'POST', cuerpo: { pedido: codigo } });
export const verPagoSimulado = (token) => api(`/pagos/simulado/${encodeURIComponent(token)}`);
export const decidirPagoSimulado = (token, aprobar) => api(`/pagos/simulado/${encodeURIComponent(token)}`, { metodo: 'POST', cuerpo: { aprobar } });

// Panel de la pastelería
export const tableroPedidos = () => api('/pedidos/panel');
// Tiempo que la pastelería se da para aceptar pedidos (15, 30, 60, 120 o 240 minutos)
// Resumen del panel (pedidos de ahora, por día, lo más pedido y próximas entregas; sin montos)
export const resumenPanel = () => api('/pedidos/panel/resumen');
export const verAjustesPedidos = () => api('/pedidos/panel/ajustes');
export const cambiarTiempoAceptar = (minutosAceptar) => api('/pedidos/panel/ajustes', { metodo: 'PATCH', cuerpo: { minutosAceptar } });
// motivo: obligatorio al rechazar (lo ve la clienta y le llega por correo)
export const cambiarEstadoPedido = (codigo, estado, motivo) => api(`/pedidos/panel/${encodeURIComponent(codigo)}/estado`, { metodo: 'PATCH', cuerpo: { estado, motivo } });
// La clienta opina de su pedido entregado: { estrellas, texto, productoId }
export const opinarPedido = (codigo, datos) => api(`/pedidos/${encodeURIComponent(codigo)}/resena`, { metodo: 'POST', cuerpo: datos });

/**
 * Lleva a la clienta a pagar.
 * - Modo simulado: va a la página de prueba de la web.
 * - Webpay real: Transbank pide un formulario POST con token_ws (no sirve un enlace normal),
 *   así que se arma ese formulario y se envía.
 */
export function irAPagar({ token, url }, navegar) {
  if (url.endsWith('/pago/simulado')) {
    navegar(`/pago/simulado?token=${encodeURIComponent(token)}`);
    return;
  }
  const form = document.createElement('form');
  form.method = 'POST';
  form.action = url;
  const campo = document.createElement('input');
  campo.type = 'hidden';
  campo.name = 'token_ws';
  campo.value = token;
  form.appendChild(campo);
  document.body.appendChild(form);
  form.submit();
}
