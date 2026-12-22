import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

/*
 * Esta parte arma el banner de la portada:
 * - A la izquierda va el texto sobre el fondo rosado.
 * - A la derecha va la imagen que elige el admin, cortada en diagonal ("/").
 *   El corte no es una línea dura: la imagen se va difuminando un poco antes de la diagonal.
 * - Si el admin no ha puesto imagen, se ve el dibujo de la torta como siempre.
 *
 * Cómo se hace la diagonal: una máscara (mask-image) con un degradado inclinado.
 * Donde la máscara es transparente la imagen no se ve; donde es negra se ve entera.
 * El ángulo (112 grados) inclina la línea; los porcentajes dicen dónde parte y termina el difuminado.
 */
const Caja = styled.section`
  /* Esta parte define dónde parte la imagen y el ancho del difuminado (se pueden ajustar aquí) */
  --inicio-foto: 42%;            /* la caja de la imagen parte en este punto del banner */
  --difuminado-desde: 24%;       /* dentro de la caja: aquí empieza a aparecer */
  --difuminado-hasta: 44%;       /* y aquí ya se ve entera (esta es la diagonal) */

  position: relative;
  overflow: hidden;              /* la imagen no se sale de las esquinas redondeadas */
  isolation: isolate;            /* el texto queda siempre encima de la imagen */
  display: grid;
  grid-template-columns: 1.2fr 1fr;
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
  }
  .foto img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    display: block;
    -webkit-mask-image: linear-gradient(112deg, transparent var(--difuminado-desde), #000 var(--difuminado-hasta));
    mask-image: linear-gradient(112deg, transparent var(--difuminado-desde), #000 var(--difuminado-hasta));
  }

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
    .foto img {
      -webkit-mask-image: linear-gradient(to bottom, #000 55%, transparent);
      mask-image: linear-gradient(to bottom, #000 55%, transparent);
    }
  }
`;

/**
 * Banner de la portada.
 * - foto: dirección de la imagen que eligió el admin (o vacío para mostrar el dibujo).
 * - children: el texto y los botones del lado izquierdo.
 */
export default function BannerPortada({ foto, children }) {
  return (
    <Caja>
      <div className="texto">{children}</div>
      {foto ? (
        // La imagen es decoración (el texto ya dice todo), por eso alt vacío.
        // fetchpriority alto: es lo primero que se ve al entrar, así carga antes.
        <div className="foto"><img src={foto} alt="" fetchpriority="high" decoding="async" /></div>
      ) : (
        <div className="dibujo"><Icono carpeta="svg-categorias" nombre="torta" tam={220} /></div>
      )}
    </Caja>
  );
}
