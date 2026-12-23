import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import Imagen from '../Imagen/Imagen.jsx';
import Estrellas from '../Estrellas/Estrellas.jsx';
import Boton from '../Boton/Boton.jsx';
import { pesos } from '../../utils/formato.js';
import { enlacePasteleria, enlaceProducto } from '../../utils/enlaces.js';

/*
 * Banner "Pastelería del momento" (se arma solo con los datos de la portada):
 * - De fondo, la foto del local (oscurecida a la izquierda para que se lea el texto). Sin foto, el rosado de siempre.
 * - A la izquierda: insignia, nombre, estrellas, dirección y botón para ver la pastelería.
 * - A la derecha: sus productos, cambiando cada 2 segundos con un fundido suave (solo mientras el banner está a la vista).
 */
const Caja = styled.div`
  position: relative;
  overflow: hidden;
  isolation: isolate;
  min-height: 340px;
  border-radius: var(--radio-xl);
  display: grid;
  grid-template-columns: 1fr 1fr;
  align-items: center;
  gap: var(--esp-5);
  padding: var(--esp-6);
  background: linear-gradient(120deg, var(--color-portada), var(--color-fondo));

  .fondo { position: absolute; inset: 0; z-index: -1; }
  .fondo img { width: 100%; height: 100%; object-fit: cover; }
  /* Oscurece el lado del texto para que se lea sobre cualquier foto */
  .fondo::after { content: ''; position: absolute; inset: 0; background: linear-gradient(90deg, rgba(58, 34, 26, 0.82) 0%, rgba(58, 34, 26, 0.55) 50%, rgba(58, 34, 26, 0.15) 100%); }
  /* Sobre la foto, los textos suaves (como el "(37)" de las estrellas) pasan a blanco suave para que se lean */
  &.con-foto { color: var(--color-blanco); --color-texto-suave: rgba(255, 255, 255, 0.85); }
  &.con-foto .direccion, &.con-foto .sub { color: rgba(255, 255, 255, 0.85); }

  .texto { display: grid; gap: var(--esp-2); justify-items: start; }
  .insignia {
    display: inline-flex; align-items: center; gap: 6px; background: var(--color-blanco); color: var(--color-primario);
    font-weight: 700; font-size: var(--tam-s); padding: 4px 12px; border-radius: 999px;
  }
  h2 { font-size: var(--tam-xxl); line-height: 1.05; margin: 0; }
  .direccion { display: flex; align-items: center; gap: 6px; color: var(--color-texto-suave); }

  /* Productos que van cambiando */
  .productos { position: relative; justify-self: center; width: min(320px, 100%); aspect-ratio: 1; }
  .producto {
    position: absolute; inset: 0; border-radius: var(--radio-xl); overflow: hidden; background: var(--color-blanco);
    box-shadow: 0 12px 30px rgba(0, 0, 0, 0.18); opacity: 0; transition: opacity 0.6s ease; display: block;
  }
  .producto.visible { opacity: 1; z-index: 1; }
  .producto .foto { position: absolute; inset: 0; display: grid; place-items: center; background: linear-gradient(135deg, #fbe3e9, var(--color-fondo)); }
  .producto .foto img.real { width: 100%; height: 100%; object-fit: cover; }
  .producto .etiqueta {
    position: absolute; left: 12px; right: 12px; bottom: 12px; background: rgba(255, 255, 255, 0.95); color: var(--color-texto);
    border-radius: var(--radio-m); padding: 8px 12px; display: flex; justify-content: space-between; gap: 8px; font-weight: 600; font-size: var(--tam-s);
  }
  @media (prefers-reduced-motion: reduce) { .producto { transition: none; } }

  @media (max-width: 820px) {
    grid-template-columns: 1fr; padding: var(--esp-5); min-height: 0;
    h2 { font-size: 32px; }
    .productos { width: min(170px, 60%); }
    .fondo::after { background: linear-gradient(180deg, rgba(58, 34, 26, 0.8), rgba(58, 34, 26, 0.45)); }
  }
`;

/**
 * - v: la vitrina de la pastelería del momento (nombre, slug, foto, direccion, comuna, promedio, productos...).
 * - activo: true si este banner es el que está a la vista en el carrusel (si no, los productos no cambian).
 */
export default function BannerMomento({ v, activo = true }) {
  const productos = v?.productos || [];
  const [actual, setActual] = useState(0);

  // Esta parte cambia de producto cada 2 segundos (no si la persona pidió menos movimiento, ni si el banner no se ve)
  useEffect(() => {
    if (!activo || productos.length < 2) return undefined;
    if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return undefined;
    const reloj = setInterval(() => setActual((n) => (n + 1) % productos.length), 2000);
    return () => clearInterval(reloj);
  }, [activo, productos.length]);

  if (!v) return null;
  const lugar = [v.direccion, v.comuna].filter(Boolean).join(', ');
  return (
    <Caja className={v.foto ? 'con-foto' : ''}>
      {v.foto && <div className="fondo"><Imagen src={v.foto} alt="" /></div>}
      <div className="texto">
        <span className="insignia"><Icono nombre="medalla-oro" tam={16} />Pastelería del momento</span>
        <h2>{v.nombre}</h2>
        <Estrellas promedio={v.promedio} total={v.totalResenas} id="banner-momento" />
        {lugar && <span className="direccion"><Icono nombre="ubicacion" tam={18} />{lugar}</span>}
        <Boton grande as={Link} to={enlacePasteleria(v.slug)}>Ver pastelería</Boton>
      </div>
      {productos.length > 0 && (
        <div className="productos" aria-live="off">
          {productos.map((p, i) => (
            <Link key={p.id} to={enlaceProducto(p)} className={`producto${i === actual ? ' visible' : ''}`}
                  tabIndex={i === actual ? 0 : -1} aria-hidden={i !== actual} aria-label={`${p.nombre}, desde ${pesos(p.precioDesde)}`}>
              <span className="foto">
                {p.foto ? <Imagen className="real" src={p.foto} alt="" /> : <Icono carpeta="svg-categorias" nombre={p.icono} tam={120} />}
              </span>
              <span className="etiqueta"><span>{p.nombre}</span><span>{pesos(p.precioDesde)}</span></span>
            </Link>
          ))}
        </div>
      )}
    </Caja>
  );
}
