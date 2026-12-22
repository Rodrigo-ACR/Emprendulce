import styled from 'styled-components';
import { colorEstrellas } from '../../utils/estrellas.js';

// Muestra 5 estrellas con el color según el promedio:
// rojo bajo 3, amarillo 3 a 3,9, verde 4 a 4,7 y ultra (degradado) desde 4,8.
const Fila = styled.span`
  display: inline-flex;
  align-items: center;
  gap: 2px;
  font-size: var(--tam-s);
  font-weight: 600;
`;

// Dibuja UNA estrella: rellena con el color que toca (o el degradado ultra) o gris si está vacía.
function Estrella({ relleno, color, id }) {
  const ultra = color === 'ultra';
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" aria-hidden="true">
      {ultra && (
        <defs>
          <linearGradient id={id} x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor="var(--estrella-ultra-1)" />
            <stop offset="1" stopColor="var(--estrella-ultra-2)" />
          </linearGradient>
        </defs>
      )}
      <path
        d="M12 2.5l2.9 6 6.6.9-4.8 4.6 1.2 6.5L12 17.4l-5.9 3.1 1.2-6.5L2.5 9.4l6.6-.9z"
        fill={relleno ? (ultra ? `url(#${id})` : `var(--estrella-${color})`) : 'var(--color-borde)'}
      />
    </svg>
  );
}

// Muestra las 5 estrellas, el promedio con un decimal y, si viene, el total de reseñas.
// Primero calcula el color según el promedio y cuántas estrellas van llenas.
export default function Estrellas({ promedio = 0, total, id = 'est' }) {
  const color = colorEstrellas(promedio);
  const llenas = Math.round(promedio);
  return (
    <Fila aria-label={`${promedio.toFixed(1)} de 5 estrellas`}>
      {[0, 1, 2, 3, 4].map((i) => (
        <Estrella key={i} relleno={i < llenas} color={color} id={`${id}-${i}`} />
      ))}
      <span>{promedio.toFixed(1)}</span>
      {total !== undefined && <span style={{ color: 'var(--color-texto-suave)', fontWeight: 400 }}>({total})</span>}
    </Fila>
  );
}
