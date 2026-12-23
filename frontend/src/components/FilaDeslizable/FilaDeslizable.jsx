import { Children, useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

/*
 * Fila de tarjetas que se desliza hacia los lados (se usa en la portada y en la página de producto).
 * - De borde a borde: la fila sale del contenedor y llega a los bordes de la pantalla, así las tarjetas
 *   de los lados se asoman desde el borde y no se ven cortadas a la mitad del contenedor.
 *   La primera tarjeta igual parte alineada con el resto del contenido.
 * - Sin barra de desplazamiento: abajo van puntitos (uno por tarjeta) que marcan dónde vas y se pueden tocar.
 * - En PC hay flechas a los lados; en celular se desliza con el dedo.
 */
const Marco = styled.div`
  position: relative;

  .pista {
    display: flex;
    gap: var(--fila-espacio, var(--esp-4));
    overflow-x: auto;
    scroll-snap-type: x mandatory;
    padding-top: var(--esp-2);
    padding-bottom: var(--esp-3);
    /* Sin barra de desplazamiento (los puntitos la reemplazan) */
    scrollbar-width: none;
  }
  .pista::-webkit-scrollbar { display: none; }
  .pista > * { scroll-snap-align: start; flex: 0 0 var(--fila-ancho, 300px); }
  /* Con varias filas: cada columna lleva las tarjetas una encima de otra */
  .pista > .columna { display: grid; gap: var(--fila-espacio, var(--esp-4)); align-content: start; }
  .pista:focus-visible { outline: 3px solid var(--color-primario); outline-offset: 4px; border-radius: var(--radio-l); }
  @media (prefers-reduced-motion: no-preference) { .pista { scroll-behavior: smooth; } }

  /* Flechas (solo PC) */
  .flecha {
    position: absolute;
    top: calc(50% - 16px);
    transform: translateY(-50%);
    z-index: 2;
    width: 48px;
    height: 48px;
    border-radius: 50%;
    border: 1px solid var(--color-borde);
    background: var(--color-blanco);
    box-shadow: var(--sombra);
    display: grid;
    place-items: center;
    cursor: pointer;
  }
  .flecha:disabled { opacity: 0; pointer-events: none; }
  /* Las flechas salen un poco del contenedor, pero sin pasarse del borde de la pantalla */
  .flecha.izq { left: calc(-1 * min(24px, var(--borde-izq, 0px)) + 4px); }
  .flecha.der { right: calc(-1 * min(24px, var(--borde-der, 0px)) + 4px); }

  /* Puntitos tipo páginas */
  .puntos { display: flex; justify-content: center; gap: 8px; margin-top: var(--esp-2); }
  .punto {
    width: 8px; height: 8px; border-radius: 999px; border: 0; padding: 0;
    background: var(--color-borde); cursor: pointer;
    transition: width 0.2s, background 0.2s;
  }
  .punto.activo { width: 26px; background: var(--color-primario); }
  .punto:focus-visible { outline: 2px solid var(--color-primario); outline-offset: 3px; }

  @media (max-width: 720px) {
    .pista > * { flex-basis: var(--fila-ancho-celular, 85%); }
    .flecha { display: none; }
  }
`;

/**
 * - etiqueta: nombre de la fila para lectores de pantalla (por ejemplo "Pastelerías y sus productos").
 * - ancho / anchoCelular: ancho de cada tarjeta (CSS), por ejemplo "min(820px, 78%)" y "88%".
 * - espacio: separación entre tarjetas (CSS).
 * - filas: cuántas tarjetas van una encima de otra en cada columna (1 si no se dice). Con 2 es un "carrusel doble".
 * - bordes: hasta dónde se estira la fila: 'ambos' (borde a borde, lo normal), 'derecha' (solo hacia la derecha,
 *   cuando a la izquierda hay otra cosa al lado) o 'ninguno'.
 * - children: las tarjetas.
 */
export default function FilaDeslizable({ etiqueta, ancho, anchoCelular, espacio, filas = 1, bordes: estirar = 'ambos', children }) {
  const marco = useRef(null);
  const pista = useRef(null);
  // Esta parte agrupa las tarjetas en columnas cuando hay más de una fila (de a 2 si filas = 2)
  const tarjetas = Children.toArray(children);
  const items = filas > 1
    ? Array.from({ length: Math.ceil(tarjetas.length / filas) }, (_, i) => (
        <div className="columna" key={`col-${i}`}>{tarjetas.slice(i * filas, i * filas + filas)}</div>))
    : tarjetas;
  const [actual, setActual] = useState(0);       // puntito encendido (al llegar al final, el último)
  const [primera, setPrimera] = useState(0);     // primera tarjeta que se ve: de aquí parten las flechas
  const [puntas, setPuntas] = useState({ inicio: true, fin: false });
  const [cabe, setCabe] = useState(false);   // true si todas las tarjetas caben sin deslizar
  const [bordes, setBordes] = useState({ izq: 0, der: 0 });

  // 1. De borde a borde: mide cuánto hay entre el contenedor y los bordes de la pantalla.
  //    Con eso la fila se estira hasta los bordes y deja ese mismo espacio adentro (la primera tarjeta queda alineada).
  const medir = useCallback(() => {
    const el = marco.current;
    if (!el) return;
    const caja = el.getBoundingClientRect();
    const pantalla = document.documentElement.clientWidth;   // sin la barra vertical del navegador
    setBordes({
      izq: estirar === 'ambos' ? Math.max(0, Math.round(caja.left)) : 0,
      der: estirar === 'ninguno' ? 0 : Math.max(0, Math.round(pantalla - caja.right)),
    });
  }, [estirar]);
  useLayoutEffect(() => {
    medir();
    const observador = new ResizeObserver(medir);
    observador.observe(document.documentElement);
    return () => observador.disconnect();
  }, [medir]);

  // 2. Al deslizar: cuál tarjeta va primero (para el puntito) y si está en una punta (para las flechas)
  const revisar = useCallback(() => {
    const el = pista.current;
    if (!el) return;
    const hijos = [...el.children];
    const inicio = el.scrollLeft;
    let cerca = 0;
    hijos.forEach((h, i) => {
      if (Math.abs(h.offsetLeft - bordes.izq - inicio) < Math.abs(hijos[cerca].offsetLeft - bordes.izq - inicio)) cerca = i;
    });
    const alFinal = inicio + el.clientWidth > el.scrollWidth - 8;
    setPrimera(cerca);
    setCabe(el.scrollWidth <= el.clientWidth + 2);   // si todo cabe, no hacen falta flechas ni puntitos
    setActual(alFinal ? hijos.length - 1 : cerca);
    setPuntas({ inicio: inicio < 8, fin: alFinal });
  }, [bordes.izq]);
  useEffect(() => { revisar(); }, [revisar, items.length, bordes.der]);

  // 3. Ir a una tarjeta (con los puntitos o las flechas).
  //    Las flechas se mueven desde la primera tarjeta que se ve (no desde el puntito encendido): al final de la fila
  //    el puntito marca la última, pero hay varias a la vista, y volver "una antes de la última" no movía nada.
  const irA = (i) => {
    const el = pista.current;
    const h = el?.children[Math.max(0, Math.min(i, el.children.length - 1))];
    if (h) el.scrollTo({ left: h.offsetLeft - bordes.izq });
  };

  if (!items.length) return null;
  const estilo = {
    '--fila-ancho': ancho, '--fila-ancho-celular': anchoCelular, '--fila-espacio': espacio,
    marginLeft: -bordes.izq, marginRight: -bordes.der,
  };
  return (
    <Marco ref={marco} style={{ '--borde-izq': `${bordes.izq}px`, '--borde-der': `${bordes.der}px` }}>
      <button type="button" className="flecha izq" onClick={() => irA(primera - 1)} disabled={puntas.inicio || cabe} aria-label="Anterior">
        <Icono carpeta="svg-flechas" nombre="izquierda" tam={22} />
      </button>
      <div className="pista" ref={pista} onScroll={revisar} tabIndex={0} role="region" aria-label={etiqueta}
           style={{ ...estilo, paddingLeft: bordes.izq, paddingRight: bordes.der, scrollPaddingLeft: bordes.izq }}>
        {items}
      </div>
      <button type="button" className="flecha der" onClick={() => irA(primera + 1)} disabled={puntas.fin || cabe} aria-label="Siguiente">
        <Icono carpeta="svg-flechas" nombre="derecha" tam={22} />
      </button>
      {items.length > 1 && !cabe && (
        <div className="puntos" role="group" aria-label={`${etiqueta}: elegir tarjeta`}>
          {items.map((_, i) => (
            <button key={i} type="button" className={`punto${i === actual ? ' activo' : ''}`} onClick={() => irA(i)}
                    aria-label={`Ir a la ${i + 1} de ${items.length}`} aria-current={i === actual ? 'true' : undefined} />
          ))}
        </div>
      )}
    </Marco>
  );
}
