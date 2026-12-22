import { Link, useLocation } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

// Botón redondo fijo abajo a la derecha para abrir el chat con Miga. No aparece en la página de Miga.
const Boton = styled(Link)`
  position: fixed;
  right: 20px;
  bottom: 20px;
  z-index: 40;
  display: flex;
  align-items: center;
  gap: var(--esp-2);
  padding: 8px 18px 8px 8px;
  border-radius: var(--radio-pildora);
  background: var(--color-blanco);
  border: 2px solid var(--color-primario);
  box-shadow: var(--sombra);
  font-family: var(--fuente-botones);
  font-weight: 700;
  color: var(--color-texto);
  transition: transform 0.15s;
  &:hover { transform: translateY(-2px); }
  @media (max-width: 560px) { padding: 6px; span { display: none; } }
`;

export default function BotonMiga() {
  const { pathname } = useLocation();
  if (pathname === '/miga') return null;
  return (
    <Boton to="/miga" aria-label="Hablar con Miga">
      <Icono carpeta="svg-logos" nombre="miga" tam={40} />
      <span>Pregúntale a Miga</span>
    </Boton>
  );
}
