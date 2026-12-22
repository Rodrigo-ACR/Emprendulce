import styled, { keyframes } from 'styled-components';
import Icono from '../Icono/Icono.jsx';

const latido = keyframes`50% { transform: scale(1.08); }`;
const Caja = styled.div`
  min-height: 50vh;
  display: grid;
  place-items: center;
  gap: var(--esp-3);
  color: var(--color-texto-suave);
  > div { animation: ${latido} 1.2s ease-in-out infinite; }
`;

// Pantalla de espera: el logo latiendo y el texto. role="status" avisa a los lectores de pantalla.
export default function Cargando({ texto = 'Calentando el horno...' }) {
  return (
    <Caja role="status">
      <div><Icono carpeta="svg-logos" nombre="logo-web-claro" tam={72} /></div>
      <p>{texto}</p>
    </Caja>
  );
}
