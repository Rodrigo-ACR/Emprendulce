import { useRef, useState } from 'react';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import Imagen from '../Imagen/Imagen.jsx';

/*
 * Galería de fotos en la página del producto.
 * - Foto grande arriba: en celular se desliza con el dedo (scroll con imán), en PC tiene flechas.
 * - Miniaturas abajo (si hay más de una): la elegida queda marcada; tocarla lleva a esa foto.
 * - Con el teclado: flechas izquierda y derecha estando sobre la galería.
 * - Sin fotos, se ve el dibujo de la categoría.
 */
const Caja = styled.div`
  display: grid;
  gap: var(--esp-3);
  .grande { position: relative; }
  .pista {
    display: flex; overflow-x: auto; scroll-snap-type: x mandatory; border-radius: var(--radio-xl);
    background: linear-gradient(135deg, #fbe3e9, var(--color-fondo));
    scrollbar-width: none;
  }
  .pista::-webkit-scrollbar { display: none; }
  @media (prefers-reduced-motion: no-preference) { .pista { scroll-behavior: smooth; } }
  .pista:focus-visible { outline: 3px solid var(--color-primario); outline-offset: 3px; }
  .cuadro { flex: 0 0 100%; aspect-ratio: 1; scroll-snap-align: center; display: grid; place-items: center; overflow: hidden; }
  .cuadro img.real { width: 100%; height: 100%; object-fit: cover; }
  .flecha {
    position: absolute; top: 50%; transform: translateY(-50%); width: 44px; height: 44px; border-radius: 50%;
    border: 1px solid var(--color-borde); background: rgba(255, 255, 255, 0.92); display: grid; place-items: center; cursor: pointer;
    box-shadow: var(--sombra);
  }
  .flecha:disabled { opacity: 0; pointer-events: none; }
  .flecha.izq { left: 12px; }
  .flecha.der { right: 12px; }
  .contador {
    position: absolute; bottom: 12px; right: 12px; background: rgba(90, 58, 46, 0.75); color: var(--color-blanco);
    padding: 2px 10px; border-radius: 999px; font-size: var(--tam-xs); font-weight: 600;
  }
  .miniaturas { display: grid; grid-template-columns: repeat(5, 1fr); gap: var(--esp-2); }
  .mini {
    aspect-ratio: 1; border-radius: var(--radio-m); overflow: hidden; border: 2px solid transparent; padding: 0; cursor: pointer;
    background: var(--color-fondo); opacity: 0.7; transition: opacity 0.15s, border-color 0.15s;
  }
  .mini img { width: 100%; height: 100%; object-fit: cover; display: block; }
  .mini.activa { border-color: var(--color-primario); opacity: 1; }
  .mini:hover, .mini:focus-visible { opacity: 1; }
  .mini:focus-visible { outline: 2px solid var(--color-primario); outline-offset: 2px; }
  @media (max-width: 720px) { .flecha { display: none; } }
`;

/**
 * - fotos: lista de direcciones (la principal primero).
 * - alt: nombre del producto (para describir las fotos).
 * - icono: dibujo de la categoría para cuando no hay fotos.
 */
export default function GaleriaFotos({ fotos = [], alt, icono, Respaldo }) {
  const pista = useRef(null);
  const [actual, setActual] = useState(0);

  // Esta parte lleva la foto grande a la posición pedida
  const irA = (i) => {
    const el = pista.current;
    if (!el) return;
    const n = Math.max(0, Math.min(i, fotos.length - 1));
    el.scrollTo({ left: n * el.clientWidth });
  };
  // Al deslizar (con el dedo o las flechas), anota cuál quedó a la vista
  const alDeslizar = () => {
    const el = pista.current;
    if (el) setActual(Math.round(el.scrollLeft / el.clientWidth));
  };
  // Flechas del teclado
  const teclas = (e) => {
    if (e.key === 'ArrowLeft') { e.preventDefault(); irA(actual - 1); }
    if (e.key === 'ArrowRight') { e.preventDefault(); irA(actual + 1); }
  };

  // Sin fotos: el dibujo de la categoría
  if (!fotos.length) return Respaldo ? <Respaldo /> : null;

  return (
    <Caja>
      <div className="grande">
        <div className="pista" ref={pista} onScroll={alDeslizar} onKeyDown={teclas} tabIndex={0} role="region"
             aria-label={`Fotos de ${alt}${fotos.length > 1 ? ': usa las flechas para ver las demás' : ''}`}>
          {fotos.map((f, i) => (
            <div className="cuadro" key={f} aria-hidden={i !== actual}>
              <Imagen className="real" src={f} alt={fotos.length > 1 ? `${alt}, foto ${i + 1} de ${fotos.length}` : alt} />
            </div>
          ))}
        </div>
        {fotos.length > 1 && (
          <>
            <button type="button" className="flecha izq" onClick={() => irA(actual - 1)} disabled={actual === 0} aria-label="Foto anterior">
              <Icono carpeta="svg-flechas" nombre="izquierda" tam={22} />
            </button>
            <button type="button" className="flecha der" onClick={() => irA(actual + 1)} disabled={actual === fotos.length - 1} aria-label="Foto siguiente">
              <Icono carpeta="svg-flechas" nombre="derecha" tam={22} />
            </button>
            <span className="contador" aria-hidden="true">{actual + 1} / {fotos.length}</span>
          </>
        )}
      </div>
      {fotos.length > 1 && (
        <div className="miniaturas" role="group" aria-label="Elegir foto">
          {fotos.map((f, i) => (
            <button key={f} type="button" className={`mini${i === actual ? ' activa' : ''}`} onClick={() => irA(i)}
                    aria-label={`Ver foto ${i + 1}`} aria-current={i === actual ? 'true' : undefined}>
              <Imagen src={f} alt="" />
            </button>
          ))}
        </div>
      )}
    </Caja>
  );
}
