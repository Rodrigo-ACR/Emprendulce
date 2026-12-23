import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import { ahoraEnChile, fechaCorta } from '../../utils/disponibilidad.js';

// Franja de aviso: amarilla si está pausada o cerrada hoy; suave si cierra en los próximos días
const Caja = styled.div`
  display: flex;
  gap: var(--esp-3);
  align-items: flex-start;
  border-radius: var(--radio-l);
  padding: var(--esp-3) var(--esp-4);
  font-size: var(--tam-s);
  background: ${(p) => (p.$fuerte ? '#FFF4D6' : 'var(--color-blanco)')};
  border: 1px solid ${(p) => (p.$fuerte ? '#E8C15A' : 'var(--color-borde)')};
  p { margin: 2px 0 0; }
  strong { font-family: var(--fuente-botones); }
`;

/**
 * Avisa a las clientas si la pastelería no está tomando pedidos.
 * - Pausada: con el mensaje que dejó la dueña.
 * - Cerrada hoy (vacaciones, feriado): hasta cuándo.
 * - Cierra pronto (en los próximos 14 días): desde y hasta cuándo, para que pidan antes.
 * Si no hay nada que avisar, no muestra nada.
 */
export default function AvisoPasteleria({ disponibilidad }) {
  if (!disponibilidad) return null;
  const hoy = ahoraEnChile().fecha;
  // 1. Pausada
  if (disponibilidad.pausada) {
    return (
      <Caja $fuerte role="status">
        <Icono nombre="alerta" tam={22} />
        <div><strong>Por ahora no está recibiendo pedidos</strong>{disponibilidad.mensajePausa && <p>{disponibilidad.mensajePausa}</p>}</div>
      </Caja>
    );
  }
  // 2. Cerrada hoy o 3. cierra pronto
  const en14 = new Date(Date.now() + 14 * 86400000);
  const limite = ahoraEnChile(en14).fecha;
  const c = (disponibilidad.cerrados || []).find((x) => x.desde <= limite && x.hasta >= hoy);
  if (!c) return null;
  const ahora = c.desde <= hoy;
  const rango = c.desde === c.hasta ? `el ${fechaCorta(c.desde)}` : `del ${fechaCorta(c.desde)} al ${fechaCorta(c.hasta)}`;
  return (
    <Caja $fuerte={ahora} role="status">
      <Icono nombre="calendario" tam={22} />
      <div>
        <strong>{ahora ? `Cerrado hasta el ${fechaCorta(c.hasta)}` : `Cerrado ${rango}`}</strong>
        <p>{c.motivo ? `${c.motivo}. ` : ''}Esos días no se pueden programar pedidos.</p>
      </div>
    </Caja>
  );
}
