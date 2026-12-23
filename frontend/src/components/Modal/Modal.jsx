import { useEffect, useRef } from 'react';
import styled from 'styled-components';

const Capa = styled.div`
  position: fixed;
  inset: 0;
  background: rgba(90, 58, 46, 0.45);
  display: grid;
  place-items: center;
  padding: var(--esp-4);
  z-index: 100;
`;
const Caja = styled.div`
  background: var(--color-blanco);
  border-radius: var(--radio-xl);
  box-shadow: var(--sombra-lg);
  padding: var(--esp-6);
  width: min(${(p) => p.$ancho || 460}px, 100%);   /* 460 por defecto; algunas ventanas piden más (por ejemplo, el editor de banners) */
  max-height: 90vh;
  overflow: auto;
`;

// Modal accesible: se cierra con Escape o tocando afuera, y devuelve el foco al salir.
// Ventana encima de la página.
export default function Modal({ abierto, alCerrar, titulo, ancho, children }) {
  const caja = useRef(null);
  // La última función para cerrar se guarda aquí: así el efecto de abajo no se repite en cada letra que se escribe
  // (antes, cada vez que la página se redibujaba, el foco volvía a la ventana y se salía del campo de texto).
  const cerrar = useRef(alCerrar);
  useEffect(() => { cerrar.current = alCerrar; }, [alCerrar]);

  // Al abrir: guarda dónde estaba el foco, lo pasa a la ventana y escucha la tecla Escape.
  // Al cerrar: deja de escuchar y devuelve el foco a donde estaba. Corre solo cuando se abre o se cierra.
  useEffect(() => {
    if (!abierto) return;
    const antes = document.activeElement;
    caja.current?.focus();
    const tecla = (e) => e.key === 'Escape' && cerrar.current();
    document.addEventListener('keydown', tecla);
    return () => {
      document.removeEventListener('keydown', tecla);
      antes?.focus?.();
    };
  }, [abierto]);
  if (!abierto) return null;
  return (
    <Capa onMouseDown={(e) => e.target === e.currentTarget && cerrar.current()}>
      <Caja role="dialog" aria-modal="true" aria-label={titulo} tabIndex={-1} ref={caja} $ancho={ancho}>
        {children}
      </Caja>
    </Capa>
  );
}
