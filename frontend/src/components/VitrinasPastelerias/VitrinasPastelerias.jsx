import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import Imagen from '../Imagen/Imagen.jsx';
import Estrellas from '../Estrellas/Estrellas.jsx';
import Verificado from '../Verificado/Verificado.jsx';
import { pesos } from '../../utils/formato.js';
import { enlacePasteleria, enlaceProducto } from '../../utils/enlaces.js';

/*
 * Esta parte arma la fila de tarjetas que se desliza hacia los lados.
 * - Cada tarjeta es una pastelería: foto chica, nombre, estrellas y dirección arriba; sus productos abajo.
 * - La tarjeta del medio queda centrada y se asoman las de los lados (scroll-snap centra sola la tarjeta).
 * - En PC hay flechas a los lados; en celular se desliza con el dedo.
 */
const Marco = styled.div`
  position: relative;

  .pista {
    display: flex;
    gap: var(--esp-4);
    overflow-x: auto;
    scroll-snap-type: x mandatory;
    padding: var(--esp-2) 11% var(--esp-4);   /* el espacio a los lados deja que se asomen las vecinas */
    scroll-padding: 0 11%;
    scrollbar-width: thin;
  }
  .pista:focus-visible { outline: 3px solid var(--color-primario); outline-offset: 4px; border-radius: var(--radio-l); }
  @media (prefers-reduced-motion: no-preference) { .pista { scroll-behavior: smooth; } }

  /* Flechas para pasar de tarjeta en PC */
  .flecha {
    position: absolute;
    top: 50%;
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
  .flecha.izq { left: 0; }
  .flecha.der { right: 0; }

  @media (max-width: 720px) {
    .pista { padding: var(--esp-2) 6% var(--esp-4); scroll-padding: 0 6%; gap: var(--esp-3); }
    .flecha { display: none; }
  }
`;

const Tarjeta = styled.article`
  flex: 0 0 min(820px, 78%);
  scroll-snap-align: center;
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: 28px;
  padding: var(--esp-5);
  display: grid;
  gap: var(--esp-4);
  position: relative;

  /* La pastelería del momento va con borde rosado y una sombra suave */
  &.momento { border: 2px solid var(--color-primario); box-shadow: var(--sombra-destacada); }

  /* Arriba: foto chica, nombre y datos */
  .cabeza { display: grid; grid-template-columns: 72px 1fr auto; gap: var(--esp-3); align-items: center; }
  .logo {
    width: 72px; height: 72px; border-radius: 18px; overflow: hidden;
    background: linear-gradient(135deg, #fbe3e9, var(--color-fondo));
    display: grid; place-items: center;
  }
  .logo img.real { width: 100%; height: 100%; object-fit: cover; }
  .datos { display: grid; gap: 2px; min-width: 0; }
  .insignia {
    display: inline-flex; align-items: center; gap: 4px; width: fit-content;
    background: var(--color-portada); color: var(--color-primario);
    font-weight: 700; font-size: var(--tam-xs); padding: 2px 10px; border-radius: 999px;
  }
  h3 { font-size: var(--tam-l); display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
  h3 a:hover { color: var(--color-primario); }
  .direccion { display: flex; align-items: center; gap: 4px; color: var(--color-texto-suave); font-size: var(--tam-s); }
  .direccion span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

  /* Abajo: los productos */
  .productos { display: grid; grid-template-columns: repeat(3, 1fr); gap: var(--esp-3); align-items: start; }
  .producto { display: grid; gap: 6px; border-radius: var(--radio-l); }
  .producto .foto {
    aspect-ratio: 1; border-radius: var(--radio-l); overflow: hidden;
    background: linear-gradient(135deg, #fbe3e9, var(--color-fondo)); display: grid; place-items: center;
    transition: transform 0.15s;
  }
  .producto .foto img.real { width: 100%; height: 100%; object-fit: cover; }   /* foto real: llena el cuadro */
  .producto .foto img:not(.real) { width: 50%; height: auto; }              /* dibujo de la categoría: chico */
  .producto:hover .foto { transform: translateY(-3px); }
  .producto strong { font-size: var(--tam-s); line-height: 1.25; }
  .producto .precio { font-family: var(--fuente-botones); font-weight: 700; color: var(--color-texto); font-size: var(--tam-s); }
  .producto .precio small { font-weight: 400; color: var(--color-texto-suave); }

  /* La flecha grande para ir a la pastelería */
  .ir {
    width: 52px; height: 52px; border-radius: 50%;
    background: var(--color-primario); display: grid; place-items: center;
    transition: transform 0.15s;
  }
  .ir img { filter: brightness(0) invert(1); }
  .ir:hover { transform: translateX(3px); }
  .mas { font-size: var(--tam-s); color: var(--color-primario); font-weight: 600; justify-self: end; }
  .mas.solo-celular { display: none; }

  @media (max-width: 720px) {
    flex-basis: 88%;
    padding: var(--esp-4);
    border-radius: 22px;
    .cabeza { grid-template-columns: 56px 1fr; align-items: start; }
    .logo { width: 56px; height: 56px; border-radius: 14px; }
    .ir { display: none; }                         /* en celular se usa el enlace de abajo */
    .mas.solo-celular { display: block; }
    h3 { font-size: var(--tam-m); }
    .direccion { align-items: start; }
    .direccion span { white-space: normal; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
    .productos { gap: var(--esp-2); }
    .producto strong { font-size: var(--tam-xs); }
  }
`;

/** Dirección con comuna y distancia, por ejemplo: "Av. Concha y Toro 1234, Puente Alto - a 2,3 km". */
function textoDireccion(v) {
  const lugar = [v.direccion, v.comuna].filter(Boolean).join(', ');
  return v.distanciaKm != null ? `${lugar} - a ${String(v.distanciaKm).replace('.', ',')} km` : lugar;
}

/** Una tarjeta: la pastelería con hasta 3 productos. */
function TarjetaVitrina({ v }) {
  const enlace = enlacePasteleria(v.slug);
  return (
    <Tarjeta className={v.delMomento ? 'momento' : ''} aria-label={v.delMomento ? `${v.nombre}, pastelería del momento` : v.nombre}>
      <div className="cabeza">
        <Link to={enlace} className="logo" tabIndex={-1} aria-hidden="true">
          {v.foto ? <Imagen className="real" src={v.foto} alt="" /> : <Icono nombre="tienda" tam={34} />}
        </Link>
        <div className="datos">
          {v.delMomento && <span className="insignia"><Icono nombre="medalla-oro" tam={14} />Pastelería del momento</span>}
          <h3><Link to={enlace}>{v.nombre}</Link>{v.verificada && <Verificado />}</h3>
          <Estrellas promedio={v.promedio} total={v.totalResenas} id={`v-${v.slug}`} />
          <div className="direccion" title={textoDireccion(v)}>
            <Icono nombre="ubicacion" tam={16} />
            <span>{textoDireccion(v)}</span>
          </div>
        </div>
        <Link to={enlace} className="ir" aria-label={`Ver todo lo de ${v.nombre}`}>
          <Icono carpeta="svg-flechas" nombre="derecha" tam={22} />
        </Link>
      </div>

      <div className="productos">
        {v.productos.map((p) => (
          <Link key={p.id} to={enlaceProducto(p)} className="producto">
            <div className="foto">
              {/* Sin foto todavía: el dibujo de su categoría */}
              {p.foto ? <Imagen className="real" src={p.foto} alt="" /> : <Icono carpeta="svg-categorias" nombre={p.icono} tam={64} />}
            </div>
            <strong>{p.nombre}</strong>
            <span className="precio"><small>desde </small>{pesos(p.precioDesde)}</span>
          </Link>
        ))}
      </div>
      {/* Enlace de abajo: "ver sus N productos" si tiene más; en celular siempre aparece (ahí no está la flecha redonda) */}
      {v.totalProductos > v.productos.length
        ? <Link to={enlace} className="mas">Ver sus {v.totalProductos} productos</Link>
        : <Link to={enlace} className="mas solo-celular">Ver pastelería</Link>}
    </Tarjeta>
  );
}

/**
 * Sección "Productos y pastelerías" de la portada.
 * - vitrinas: lista que entrega el catálogo (la del momento viene primero).
 * Las flechas mueven la fila una tarjeta; se esconden al llegar a cada punta.
 */
export default function VitrinasPastelerias({ vitrinas }) {
  const pista = useRef(null);
  const [puntas, setPuntas] = useState({ inicio: true, fin: false });

  // Esta parte revisa si la fila está al principio o al final, para esconder la flecha que no sirve
  const revisar = () => {
    const el = pista.current;
    if (!el) return;
    setPuntas({ inicio: el.scrollLeft < 8, fin: el.scrollLeft + el.clientWidth > el.scrollWidth - 8 });
  };
  useEffect(() => {
    revisar();
    window.addEventListener('resize', revisar);
    return () => window.removeEventListener('resize', revisar);
  }, [vitrinas]);

  // Mueve la fila el ancho de una tarjeta (dir = -1 a la izquierda, 1 a la derecha)
  const mover = (dir) => {
    const el = pista.current;
    const tarjeta = el?.querySelector('article');
    if (!el || !tarjeta) return;
    el.scrollBy({ left: dir * (tarjeta.offsetWidth + 16) });
  };

  if (!vitrinas?.length) return null;
  return (
    <Marco>
      <button type="button" className="flecha izq" onClick={() => mover(-1)} disabled={puntas.inicio} aria-label="Pastelería anterior">
        <Icono carpeta="svg-flechas" nombre="izquierda" tam={22} />
      </button>
      <div className="pista" ref={pista} onScroll={revisar} tabIndex={0} role="region" aria-label="Pastelerías y sus productos">
        {vitrinas.map((v) => <TarjetaVitrina key={v.slug} v={v} />)}
      </div>
      <button type="button" className="flecha der" onClick={() => mover(1)} disabled={puntas.fin} aria-label="Pastelería siguiente">
        <Icono carpeta="svg-flechas" nombre="derecha" tam={22} />
      </button>
    </Marco>
  );
}
