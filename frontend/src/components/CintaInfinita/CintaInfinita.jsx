import styled, { keyframes } from 'styled-components';

// Movimiento: la cinta lleva la lista dos veces; al llegar a la mitad vuelve al inicio sin que se note (infinito)
const avanzar = keyframes`
  from { transform: translateX(0); }
  to   { transform: translateX(-50%); }
`;

const Marco = styled.div`
  position: relative;
  overflow: hidden;
  /* Bordes que se desvanecen, para que las tarjetas entren y salgan suave */
  mask-image: linear-gradient(90deg, transparent, #000 6%, #000 94%, transparent);
  -webkit-mask-image: linear-gradient(90deg, transparent, #000 6%, #000 94%, transparent);
  padding: var(--esp-2) 0;

  /* Quien pidió "reducir movimiento" en su equipo ve las tarjetas quietas y las recorre con el dedo */
  @media (prefers-reduced-motion: reduce) {
    overflow-x: auto;
    mask-image: none;
    -webkit-mask-image: none;
  }
`;

const Cinta = styled.ul`
  display: flex;
  gap: ${(p) => p.$espacio};
  width: max-content;
  list-style: none;
  margin: 0;
  padding: 0;
  animation: ${avanzar} ${(p) => p.$segundos}s linear infinite;
  /* Se detiene al pasar el mouse o al llegar con el teclado */
  ${Marco}:hover &, &:focus-within { animation-play-state: paused; }
  @media (prefers-reduced-motion: reduce) {
    animation: none;
    li[aria-hidden='true'] { display: none; }   /* sin la copia, porque no hay vuelta infinita */
  }
`;

/**
 * Cinta que se mueve sola y no se acaba nunca (la usan el carrusel de pastelerías y las categorías).
 * - items: la lista. Si son pocos, se repiten hasta llenar el ancho (minimo por vuelta).
 * - dibujar(item, copia): devuelve la tarjeta. "copia" = repetición: hay que esconderla del teclado.
 * - segundosPorItem: velocidad (más segundos, más lento).
 * Las repeticiones se esconden de los lectores de pantalla (aria-hidden), así la lista se lee una sola vez.
 * Se detiene con el mouse o el teclado, y queda quieta con "reducir movimiento".
 */
export default function CintaInfinita({ items, dibujar, clave, etiqueta, minimo = 8, segundosPorItem = 5, espacio = 'var(--esp-4)' }) {
  if (!items?.length) return null;

  // Esta parte arma una vuelta con al menos "minimo" tarjetas, repitiendo la lista si hace falta
  const vuelta = [];
  while (vuelta.length < Math.max(minimo, items.length)) vuelta.push(...items);

  // En esta parte va la vuelta dos veces seguidas: así, al llegar a la mitad, empieza de nuevo sin salto
  return (
    <Marco>
      <Cinta $segundos={vuelta.length * segundosPorItem} $espacio={espacio} aria-label={etiqueta}>
        {vuelta.map((it, i) => {
          const copia = i >= items.length;
          return <li key={`a-${clave(it)}-${i}`} aria-hidden={copia || undefined}>{dibujar(it, copia)}</li>;
        })}
        {vuelta.map((it, i) => <li key={`b-${clave(it)}-${i}`} aria-hidden>{dibujar(it, true)}</li>)}
      </Cinta>
    </Marco>
  );
}
