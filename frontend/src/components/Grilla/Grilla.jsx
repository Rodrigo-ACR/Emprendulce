import styled from 'styled-components';

// Grilla que acomoda las tarjetas solas según el ancho de la pantalla.
const Grilla = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(${(p) => p.$min || 230}px, 1fr));
  gap: var(--esp-4);
`;

export default Grilla;
