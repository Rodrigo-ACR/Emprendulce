import { useRef } from 'react';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

/*
 * Esta parte arma el banner de la portada:
 * - A la izquierda va el texto sobre el fondo rosado.
 * - En la mitad derecha va la imagen que elige el admin, cortada en diagonal ("/").
 *   El admin la puede acomodar: moverla a los lados, arriba o abajo, y acercarla (zoom).
 *   El corte no es una línea dura: la imagen se va difuminando un poco antes de la diagonal.
 * - Si el admin no ha puesto imagen, se ve el dibujo de la torta como siempre.
 *
 * Cómo se hace la diagonal: una máscara (mask-image) con un degradado inclinado.
 * Donde la máscara es transparente la imagen no se ve; donde es negra se ve entera.
 * El ángulo (112 grados) inclina la línea; los porcentajes dicen dónde parte y termina el difuminado.
 * La máscara va en la caja (.foto) y no en la imagen: así, al mover o acercar la imagen, la diagonal no se mueve.
 */
const Caja = styled.section`
  /* Esta parte define dónde parte la imagen y el ancho del difuminado (se pueden ajustar aquí) */
  --inicio-foto: 38%;            /* la caja de la imagen parte en este punto del banner */
  --difuminado-desde: 20%;       /* dentro de la caja: aquí empieza a aparecer */
  --difuminado-hasta: 36%;       /* y aquí ya se ve entera: la diagonal queda al medio del banner */

  position: relative;
  overflow: hidden;              /* la imagen no se sale de las esquinas redondeadas */
  isolation: isolate;            /* el texto queda siempre encima de la imagen */
  display: grid;
  grid-template-columns: 1fr 1fr;     /* mitad texto, mitad imagen */
  gap: var(--esp-5);
  align-items: center;
  min-height: 340px;
  background: linear-gradient(120deg, var(--color-portada), var(--color-fondo));
  border-radius: var(--radio-xl);
  padding: var(--esp-6);

  .texto { position: relative; z-index: 1; }
  h1 { font-size: var(--tam-xxl); }
  em { font-family: var(--fuente-destacado); color: var(--color-primario); }
  p { color: var(--color-texto-suave); }
  .botones { display: flex; gap: var(--esp-3); flex-wrap: wrap; }
  .dibujo { display: flex; justify-content: center; position: relative; z-index: 1; }

  /* Esta parte pone la imagen detrás, ocupando la derecha del banner, con la diagonal difuminada */
  .foto {
    position: absolute;
    inset: 0 0 0 var(--inicio-foto);
    z-index: 0;
    overflow: hidden;            /* al acercar, la imagen no se sale de su mitad */
    -webkit-mask-image: linear-gradient(112deg, transparent var(--difuminado-desde), #000 var(--difuminado-hasta));
    mask-image: linear-gradient(112deg, transparent var(--difuminado-desde), #000 var(--difuminado-hasta));
  }
  /* Esta parte acomoda la imagen con el ajuste del admin: --x y --y eligen qué parte se ve, --zoom la acerca */
  .foto img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    object-position: var(--x, 50%) var(--y, 50%);
    transform: scale(var(--zoom, 1));
    transform-origin: var(--x, 50%) var(--y, 50%);
    display: block;
    user-select: none;
    -webkit-user-drag: none;
  }
  /* En la vista previa del admin la imagen se puede arrastrar con el mouse o el dedo */
  .foto.movible { z-index: 2; cursor: grab; touch-action: none; }
  .foto.movible:active { cursor: grabbing; }

  /* En celular: la imagen pasa arriba como una franja que se difumina hacia el texto */
  @media (max-width: 820px) {
    grid-template-columns: 1fr;
    min-height: 0;
    padding: var(--esp-5);
    h1 { font-size: 32px; }
    .dibujo { display: none; }
    .foto {
      position: relative;
      inset: auto;
      order: -1;
      height: 170px;
      margin: calc(var(--esp-5) * -1) calc(var(--esp-5) * -1) 0;
    }
    .foto {
      -webkit-mask-image: linear-gradient(to bottom, #000 55%, transparent);
      mask-image: linear-gradient(to bottom, #000 55%, transparent);
    }
  }
`;

/**
 * Banner de la portada.
 * - foto: dirección de la imagen que eligió el admin (o vacío para mostrar el dibujo).
 * - ajuste: { x, y, zoom } cómo se acomoda la imagen (x e y de 0 a 100, zoom de 100 a 200). Si no viene, va centrada.
 * - alMover: solo en la vista previa del admin. Si viene, la imagen se puede arrastrar y avisa el nuevo { x, y }.
 * - children: el texto y los botones del lado izquierdo.
 */
export default function BannerPortada({ foto, ajuste, alMover, children }) {
  const arrastre = useRef(null);
  const a = ajuste || { x: 50, y: 50, zoom: 100 };
  // Esta parte pasa el ajuste a variables de CSS que usa la imagen
  const estilo = { '--x': `${a.x}%`, '--y': `${a.y}%`, '--zoom': a.zoom / 100 };

  // Al empezar a arrastrar: anota dónde partió el dedo o el mouse y el ajuste de ese momento
  const bajar = (e) => {
    if (!alMover) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    const caja = e.currentTarget.getBoundingClientRect();
    arrastre.current = { px: e.clientX, py: e.clientY, x: a.x, y: a.y, ancho: caja.width, alto: caja.height };
  };
  // Mientras arrastra: mover la imagen a la derecha muestra más de su lado izquierdo (por eso se resta)
  const mover = (e) => {
    const d = arrastre.current;
    if (!d) return;
    const limitar = (v) => Math.round(Math.min(100, Math.max(0, v)));
    alMover({
      x: limitar(d.x - ((e.clientX - d.px) / d.ancho) * 100),
      y: limitar(d.y - ((e.clientY - d.py) / d.alto) * 100),
    });
  };
  const soltar = () => { arrastre.current = null; };

  return (
    <Caja>
      <div className="texto">{children}</div>
      {foto ? (
        // La imagen es decoración (el texto ya dice todo), por eso alt vacío.
        // fetchpriority alto: es lo primero que se ve al entrar, así carga antes.
        <div className={`foto${alMover ? ' movible' : ''}`} style={estilo}
             onPointerDown={bajar} onPointerMove={mover} onPointerUp={soltar} onPointerCancel={soltar}>
          <img src={foto} alt="" fetchpriority="high" decoding="async" draggable="false" />
        </div>
      ) : (
        <div className="dibujo"><Icono carpeta="svg-categorias" nombre="torta" tam={220} /></div>
      )}
    </Caja>
  );
}
