import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../Boton/Boton.jsx';

/*
 * Banner propio del admin: su imagen de fondo (con el ajuste de posición y zoom) y el texto donde él elija:
 * izquierda, centro o derecha. Del lado del texto la imagen se oscurece un poco para que siempre se lea.
 */
const Caja = styled.div`
  position: relative;
  overflow: hidden;
  isolation: isolate;
  min-height: 340px;
  border-radius: var(--radio-xl);
  display: flex;
  align-items: center;
  padding: var(--esp-6);
  background: linear-gradient(120deg, var(--color-portada), var(--color-fondo));
  color: var(--color-blanco);
  --color-texto-suave: rgba(255, 255, 255, 0.85);

  .fondo { position: absolute; inset: 0; z-index: -1; overflow: hidden; }
  .fondo img {
    width: 100%; height: 100%; object-fit: cover;
    object-position: var(--x, 50%) var(--y, 50%);
    transform: scale(var(--zoom, 1)); transform-origin: var(--x, 50%) var(--y, 50%);
  }
  .fondo::after { content: ''; position: absolute; inset: 0; }
  &.izquierda { justify-content: flex-start; }
  &.izquierda .fondo::after { background: linear-gradient(90deg, rgba(58, 34, 26, 0.8), rgba(58, 34, 26, 0.1) 70%); }
  &.centro { justify-content: center; text-align: center; }
  &.centro .fondo::after { background: rgba(58, 34, 26, 0.5); }
  &.derecha { justify-content: flex-end; text-align: right; }
  &.derecha .fondo::after { background: linear-gradient(270deg, rgba(58, 34, 26, 0.8), rgba(58, 34, 26, 0.1) 70%); }
  &.sin-foto { color: var(--color-texto); }

  .texto { display: grid; gap: var(--esp-3); max-width: 520px; }
  &.centro .texto { justify-items: center; }
  &.derecha .texto { justify-items: end; }
  &.izquierda .texto { justify-items: start; }
  h2 { font-size: var(--tam-xxl); line-height: 1.05; margin: 0; text-wrap: balance; }
  p { margin: 0; font-size: var(--tam-l); opacity: 0.92; }

  @media (max-width: 820px) {
    min-height: 300px; padding: var(--esp-5);
    h2 { font-size: 30px; }
    p { font-size: var(--tam-m); }
  }
`;

/** - b: { foto, ajuste: {x, y, zoom}, titulo, texto, boton, enlace, posicion } */
export default function BannerPropio({ b }) {
  const a = b.ajuste || { x: 50, y: 50, zoom: 100 };
  const estilo = { '--x': `${a.x}%`, '--y': `${a.y}%`, '--zoom': a.zoom / 100 };
  return (
    <Caja className={`${b.posicion || 'izquierda'}${b.foto ? '' : ' sin-foto'}`}>
      {/* La imagen es decoración: el título ya dice de qué se trata */}
      {b.foto && <div className="fondo" style={estilo}><img src={b.foto} alt="" decoding="async" /></div>}
      <div className="texto">
        {b.titulo && <h2>{b.titulo}</h2>}
        {b.texto && <p>{b.texto}</p>}
        {/* El enlace siempre es una página de Emprendulce (el servidor no acepta otros) */}
        {b.boton && b.enlace && <Boton grande as={Link} to={b.enlace}>{b.boton}</Boton>}
      </div>
    </Caja>
  );
}
