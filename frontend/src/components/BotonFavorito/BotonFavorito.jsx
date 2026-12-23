import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import { useFavoritos } from '../../hooks/useFavoritos.jsx';

// Corazón redondo: gris si no es favorito, rojo (con un saltito) si lo es
const Boton = styled.button`
  width: ${(p) => p.$tam + 16}px;
  height: ${(p) => p.$tam + 16}px;
  border-radius: 50%;
  border: none;
  background: rgba(255, 255, 255, 0.92);
  box-shadow: 0 2px 8px rgba(90, 58, 46, 0.18);
  display: grid;
  place-items: center;
  cursor: pointer;
  padding: 0;
  transition: transform 0.15s;
  img { transition: filter 0.2s, opacity 0.2s, transform 0.2s; }
  &[aria-pressed='false'] img { filter: grayscale(1); opacity: 0.45; }
  &[aria-pressed='true'] img { transform: scale(1.08); }
  &:hover { transform: scale(1.08); }
  &:focus-visible { outline: 2px solid var(--color-primario); outline-offset: 2px; }
  @media (prefers-reduced-motion: reduce) { transition: none; img { transition: none; } &:hover { transform: none; } }
`;

/**
 * Botón de favorito de un producto.
 * - id: id del producto. nombre: para el lector de pantalla ("Guardar Empolvados en favoritos").
 * - tam: tamaño del corazón en píxeles.
 */
export default function BotonFavorito({ id, nombre, tam = 20, className }) {
  const { esFavorito, cambiar } = useFavoritos();
  const activo = esFavorito(id);
  return (
    <Boton type="button" className={className} $tam={tam} aria-pressed={activo}
           aria-label={activo ? `Quitar ${nombre} de favoritos` : `Guardar ${nombre} en favoritos`}
           title={activo ? 'Quitar de favoritos' : 'Guardar en favoritos'}
           onClick={(e) => { e.preventDefault(); e.stopPropagation(); cambiar(id); }}>
      <Icono nombre="corazon" tam={tam} />
    </Boton>
  );
}
