import { useEffect, useRef, useState } from 'react';
import styled from 'styled-components';

// El mono del inicio de sesión (el mismo del prototipo).
// - Con la contraseña en puntitos, mira el mouse; al escribir, mira hacia abajo, al formulario.
// - Cuando la contraseña se ve en letras (tapado = true), se tapa los ojos con las manos para no mirarla.
// - Al tocarlo, avisa con alTocar (la página lo usa para mostrar u ocultar la contraseña).

const Circulo = styled.button`
  width: 150px;
  height: 150px;
  border-radius: 50%;
  border: 1px solid var(--color-borde);
  background: var(--color-fondo);
  overflow: hidden;
  position: relative;
  margin: 0 auto calc(-1 * var(--esp-6));
  z-index: 2;
  padding: 0;
  display: grid;
  place-items: center;
  svg { position: absolute; width: 138px; height: 138px; }
  .manos { transition: transform 0.25s ease-in; transform: ${(p) => (p.$tapado ? 'none' : 'translateY(130px)')}; }
  @media (prefers-reduced-motion: reduce) { .manos { transition: none; } }
`;

// Posición base de cada ojo dentro del dibujo
const BASE = { d: 40.7, i: 23.3, y: 31.7 };

export default function Mono({ tapado, escribiendo, alTocar }) {
  const ref = useRef(null);
  // Hacia dónde mira: desplazamiento de los ojos en x e y (máximo unos 2 puntos)
  const [mira, setMira] = useState({ x: 0, y: 0 });

  // Mientras escribe, mira hacia abajo (al formulario); si no, vuelve al centro
  useEffect(() => {
    setMira(escribiendo ? { x: 0, y: 3 } : { x: 0, y: 0 });
  }, [escribiendo]);

  // Sigue al mouse con los ojos (solo si no está escribiendo ni tapado)
  useEffect(() => {
    const mover = (e) => {
      if (escribiendo || tapado || !ref.current) return;
      const r = ref.current.getBoundingClientRect();
      const dx = e.clientX - (r.left + r.width / 2);
      const dy = e.clientY - (r.top + r.height / 2);
      const dist = Math.max(1, Math.hypot(dx, dy));
      setMira({ x: (dx / dist) * 2.2, y: (dy / dist) * 2 });
    };
    document.addEventListener('mousemove', mover);
    return () => document.removeEventListener('mousemove', mover);
  }, [escribiendo, tapado]);

  // Coordenadas finales de cada ojo
  const ojoD = { x: BASE.d + mira.x, y: BASE.y + mira.y };
  const ojoI = { x: BASE.i + mira.x, y: BASE.y + mira.y };

  return (
    <Circulo
      type="button"
      ref={ref}
      $tapado={tapado}
      onClick={alTocar}
      aria-label={tapado ? 'Ocultar la contraseña' : 'Mostrar la contraseña'}
      title="Toca al mono para mostrar u ocultar la contraseña"
    >
      {/* La cara con los ojos que se mueven */}
      <svg viewBox="0 0 64 64" aria-hidden="true">
        <ellipse cx="53.7" cy="33" rx="8.3" ry="8.2" fill="#89664c"/><ellipse cx="53.7" cy="33" rx="5.4" ry="5.4" fill="#ffc5d3"/><ellipse cx="10.2" cy="33" rx="8.2" ry="8.2" fill="#89664c"/><ellipse cx="10.2" cy="33" rx="5.4" ry="5.4" fill="#ffc5d3"/><g fill="#89664c"><path d="m43.4 10.8c1.1-.6 1.9-.9 1.9-.9-3.2-1.1-6-1.8-8.5-2.1 1.3-1 2.1-1.3 2.1-1.3-20.4-2.9-30.1 9-30.1 19.5h46.4c-.7-7.4-4.8-12.4-11.8-15.2"/><path d="m55.3 27.6c0-9.7-10.4-17.6-23.3-17.6s-23.3 7.9-23.3 17.6c0 2.3.6 4.4 1.6 6.4-1 2-1.6 4.2-1.6 6.4 0 9.7 10.4 17.6 23.3 17.6s23.3-7.9 23.3-17.6c0-2.3-.6-4.4-1.6-6.4 1-2 1.6-4.2 1.6-6.4"/></g><path d="m52 28.2c0-16.9-20-6.1-20-6.1s-20-10.8-20 6.1c0 4.7 2.9 9 7.5 11.7-1.3 1.7-2.1 3.6-2.1 5.7 0 6.1 6.6 11 14.7 11s14.7-4.9 14.7-11c0-2.1-.8-4-2.1-5.7 4.4-2.7 7.3-7 7.3-11.7" fill="#e0ac7e"/><g fill="#3b302a"><path d="m35.1 38.7c0 1.1-.4 2.1-1 2.1-.6 0-1-.9-1-2.1 0-1.1.4-2.1 1-2.1.6.1 1 1 1 2.1"/><path d="m30.9 38.7c0 1.1-.4 2.1-1 2.1-.6 0-1-.9-1-2.1 0-1.1.4-2.1 1-2.1.5.1 1 1 1 2.1"/><ellipse cx={ojoD.x} cy={ojoD.y} rx="3.5" ry="4.5"/><ellipse cx={ojoI.x} cy={ojoI.y} rx="3.5" ry="4.5"/></g><path d="M26 47 q6 4 12 0" stroke="#3c302a" strokeWidth="2" fill="none" strokeLinecap="round"/>
      </svg>
      {/* Las manos: suben a tapar los ojos cuando la contraseña se ve */}
      <svg className="manos" viewBox="0 0 64 64" aria-hidden="true">
        <path fill="#89664C" d="M9.4,32.5L2.1,61.9H14c-1.6-7.7,4-21,4-21L9.4,32.5z"/><path fill="#FFD6BB" d="M15.8,24.8c0,0,4.9-4.5,9.5-3.9c2.3,0.3-7.1,7.6-7.1,7.6s9.7-8.2,11.7-5.6c1.8,2.3-8.9,9.8-8.9,9.8s10-8.1,9.6-4.6c-0.3,3.8-7.9,12.8-12.5,13.8C11.5,43.2,6.3,39,9.8,24.4C11.6,17,13.3,25.2,15.8,24.8"/><path fill="#89664C" d="M54.8,32.5l7.3,29.4H50.2c1.6-7.7-4-21-4-21L54.8,32.5z"/><path fill="#FFD6BB" d="M48.4,24.8c0,0-4.9-4.5-9.5-3.9c-2.3,0.3,7.1,7.6,7.1,7.6s-9.7-8.2-11.7-5.6c-1.8,2.3,8.9,9.8,8.9,9.8s-10-8.1-9.7-4.6c0.4,3.8,8,12.8,12.6,13.8c6.6,1.3,11.8-2.9,8.3-17.5C52.6,17,50.9,25.2,48.4,24.8"/>
      </svg>
    </Circulo>
  );
}
