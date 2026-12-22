import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import { pesos } from '../../utils/formato.js';

// Tarjeta oscura de un pack sorpresa Merma Cero, con su nivel (oro, plata, bronce).
const COLOR = { oro: 'var(--color-oro)', plata: 'var(--color-plata)', bronce: 'var(--color-bronce)' };

const Tarjeta = styled(Link)`
  background: var(--color-texto);
  color: var(--color-fondo);
  border-radius: var(--radio-l);
  border: 2px solid ${(p) => COLOR[p.$nivel] || 'transparent'};
  padding: var(--esp-4);
  display: grid;
  gap: var(--esp-2);
  .nivel { font-size: var(--tam-xs); letter-spacing: 2px; color: ${(p) => COLOR[p.$nivel] || 'var(--color-acento)'}; display: flex; gap: 6px; align-items: center; }
  h3 { color: var(--color-blanco); font-size: var(--tam-l); }
  .pa { font-size: var(--tam-s); opacity: 0.85; }
  .precio { display: flex; align-items: baseline; gap: var(--esp-2); }
  s { opacity: 0.6; font-size: var(--tam-s); }
  b { font-family: var(--fuente-botones); font-size: 24px; color: var(--color-acento); }
`;

export default function TarjetaPack({ k }) {
  // Hora de retiro en formato 20:30
  const hasta = new Date(k.retiroHasta).toLocaleTimeString('es-CL', { hour: '2-digit', minute: '2-digit', hour12: false });
  return (
    <Tarjeta to={`/p/${k.slug}`} $nivel={k.nivel}>
      <span className="nivel">
        {k.nivel && <Icono nombre={`medalla-${k.nivel}`} tam={16} />}
        {k.nivel ? `MERMA ${k.nivel.toUpperCase()}` : 'MERMA CERO'}
      </span>
      <h3>{k.titulo}</h3>
      <span className="pa">{k.pasteleria}, a {String(k.distanciaKm).replace('.', ',')} km. Retiro hasta las {hasta}</span>
      <div className="precio"><s>{pesos(k.precioOriginal)}</s><b>{pesos(k.precio)}</b></div>
      <span className="pa">Quedan {k.disponibles}</span>
    </Tarjeta>
  );
}
