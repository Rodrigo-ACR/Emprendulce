import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

// Marcador temporal mientras se construye cada página.
const Caja = styled.section`
  display: grid;
  justify-items: center;
  text-align: center;
  gap: var(--esp-3);
  padding: var(--esp-7) var(--esp-4);
  h1 { font-size: var(--tam-xl); }
  p { color: var(--color-texto-suave); max-width: 480px; margin: 0; }
`;

// Muestra un dibujo, el título y la descripción de lo que irá en esa página.
export default function PaginaEnConstruccion({ titulo, descripcion, icono = 'torta' }) {
  return (
    <Caja>
      <Icono carpeta="svg-categorias" nombre={icono} tam={96} />
      <h1>{titulo}</h1>
      <p>{descripcion}</p>
    </Caja>
  );
}
