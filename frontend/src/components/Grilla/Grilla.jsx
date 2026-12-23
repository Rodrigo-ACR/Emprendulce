import styled from 'styled-components';

// Grilla que acomoda las tarjetas solas según el ancho de la pantalla.
// Con $dosEnCelular, en pantallas chicas van 2 por fila (en vez de 1) para no tener que bajar tanto.
const Grilla = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(${(p) => p.$min || 230}px, 1fr));
  gap: var(--esp-4);
  ${(p) => p.$dosEnCelular && `
    @media (max-width: 560px) {
      grid-template-columns: repeat(2, minmax(0, 1fr));
      gap: var(--esp-3);
    }
  `}
`;

export default Grilla;
