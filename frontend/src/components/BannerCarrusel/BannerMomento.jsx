import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import styled, { keyframes } from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import Imagen from '../Imagen/Imagen.jsx';
import Estrellas from '../Estrellas/Estrellas.jsx';
import { pesos } from '../../utils/formato.js';
import { enlacePasteleria, enlaceProducto } from '../../utils/enlaces.js';

/*
 * Banner "Pastelería del momento", versión premium:
 * - Fondo chocolate oscuro con la foto del local por debajo y un brillo dorado; borde dorado alrededor.
 * - Insignia dorada con la copa (con un brillo que pasa cada tanto) y el nombre de la pastelería en dorado.
 * - Destellos dorados que titilan suave. Botón dorado.
 * - A la derecha, sus productos favoritos (los más comentados) en un marco dorado, cambiando cada 2 segundos,
 *   con puntitos que marcan cuál se ve.
 * Todo lo que se mueve se detiene si la persona pidió menos movimiento.
 */
const brillo = keyframes`
  0%, 70% { transform: translateX(-120%) skewX(-20deg); }
  100% { transform: translateX(220%) skewX(-20deg); }
`;
const titila = keyframes`
  0%, 100% { opacity: 0.25; transform: scale(0.8) rotate(0deg); }
  50% { opacity: 1; transform: scale(1.1) rotate(20deg); }
`;

// El borde dorado: una caja con fondo degradado dorado y 2 px de relleno; adentro va el banner
const Marco = styled.div`
  height: 100%;
  padding: 2px;
  border-radius: calc(var(--radio-xl) + 2px);
  background: linear-gradient(135deg, var(--dorado-claro), var(--dorado) 35%, var(--dorado-oscuro) 65%, var(--dorado-claro));
  box-shadow: 0 14px 40px rgba(36, 20, 15, 0.28);
`;

const Caja = styled.div`
  position: relative;
  overflow: hidden;
  isolation: isolate;
  height: 100%;
  min-height: 340px;
  border-radius: var(--radio-xl);
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  align-items: center;
  gap: var(--esp-5);
  padding: var(--esp-6);
  color: var(--color-blanco);
  background: var(--chocolate-oscuro);
  /* Los textos suaves (como el "(37)" de las estrellas) en blanco suave sobre el fondo oscuro */
  --color-texto-suave: rgba(255, 255, 255, 0.78);

  /* Foto del local por debajo, oscurecida, y un brillo dorado arriba a la derecha */
  .fondo { position: absolute; inset: 0; z-index: -2; }
  .fondo img { width: 100%; height: 100%; object-fit: cover; opacity: 0.38; filter: saturate(0.85); }
  &::before {
    content: ''; position: absolute; inset: 0; z-index: -1;
    background:
      radial-gradient(circle at 78% 28%, rgba(212, 175, 55, 0.35), transparent 45%),
      linear-gradient(90deg, rgba(36, 20, 15, 0.95) 0%, rgba(36, 20, 15, 0.75) 45%, rgba(36, 20, 15, 0.35) 100%);
  }

  /* Destellos dorados (estrellitas de 4 puntas hechas con CSS) */
  .destello {
    position: absolute; width: 14px; height: 14px; z-index: 0; pointer-events: none;
    background: var(--dorado-claro);
    clip-path: polygon(50% 0, 62% 38%, 100% 50%, 62% 62%, 50% 100%, 38% 62%, 0 50%, 38% 38%);
    animation: ${titila} 3.2s ease-in-out infinite;
  }
  .d1 { top: 14%; left: 46%; }
  .d2 { top: 70%; left: 52%; width: 10px; height: 10px; animation-delay: 1.1s; }
  .d3 { top: 22%; right: 6%; width: 18px; height: 18px; animation-delay: 2s; }
  .d4 { bottom: 12%; left: 6%; width: 9px; height: 9px; animation-delay: 0.6s; }

  .texto { display: grid; gap: var(--esp-2); justify-items: start; position: relative; z-index: 1; }
  .insignia {
    position: relative; overflow: hidden;
    display: inline-flex; align-items: center; gap: 8px;
    background: linear-gradient(135deg, var(--dorado-claro), var(--dorado) 60%, var(--dorado-oscuro));
    color: var(--chocolate-oscuro); font-weight: 800; font-size: var(--tam-s); letter-spacing: 0.5px; text-transform: uppercase;
    padding: 6px 14px; border-radius: 999px; box-shadow: 0 4px 14px rgba(212, 175, 55, 0.35);
  }
  .insignia::after {
    content: ''; position: absolute; top: 0; bottom: 0; width: 40%;
    background: linear-gradient(90deg, transparent, rgba(255, 255, 255, 0.75), transparent);
    animation: ${brillo} 4s ease-in-out infinite;
  }
  h2 {
    font-size: 54px; line-height: 1.02; margin: 4px 0 0;
    background: linear-gradient(180deg, #FFF6D6 0%, var(--dorado-claro) 45%, var(--dorado) 100%);
    -webkit-background-clip: text; background-clip: text; color: transparent;
    text-shadow: 0 2px 18px rgba(212, 175, 55, 0.25);
  }
  .linea { width: 72px; height: 3px; border-radius: 3px; background: linear-gradient(90deg, var(--dorado), transparent); }
  .datos { display: flex; align-items: center; gap: var(--esp-3); flex-wrap: wrap; }
  .elegida { color: rgba(255, 255, 255, 0.85); font-size: var(--tam-s); margin: 0; }
  .elegida b { color: var(--dorado-claro); }
  .direccion { display: flex; align-items: center; gap: 6px; color: rgba(255, 255, 255, 0.85); font-size: var(--tam-s); }
  .acciones { display: flex; align-items: center; gap: var(--esp-4); flex-wrap: wrap; margin-top: var(--esp-2); }
  .boton {
    display: inline-flex; align-items: center; gap: 8px; padding: 12px 22px; border-radius: 12px;
    background: linear-gradient(135deg, var(--dorado-claro), var(--dorado) 55%, var(--dorado-oscuro));
    color: var(--chocolate-oscuro); font-family: var(--fuente-botones); font-weight: 800; font-size: var(--tam-m);
    box-shadow: 0 6px 18px rgba(212, 175, 55, 0.35); transition: transform 0.15s, box-shadow 0.15s;
  }
  .boton:hover { transform: translateY(-2px); box-shadow: 0 10px 24px rgba(212, 175, 55, 0.45); }
  .boton img { filter: brightness(0.2); }
  .mas { color: var(--dorado-claro); font-weight: 600; font-size: var(--tam-s); text-decoration: underline; text-underline-offset: 4px; }

  /* Productos en marco dorado, cambiando cada 2 segundos */
  .vitrina { position: relative; z-index: 1; justify-self: center; width: min(300px, 100%); display: grid; gap: var(--esp-2); justify-items: center; }
  .productos {
    position: relative; width: 100%; aspect-ratio: 1; border-radius: var(--radio-xl); padding: 3px;
    background: linear-gradient(135deg, var(--dorado-claro), var(--dorado-oscuro));
    box-shadow: 0 18px 40px rgba(0, 0, 0, 0.45);
  }
  .producto {
    position: absolute; inset: 3px; border-radius: calc(var(--radio-xl) - 3px); overflow: hidden; background: var(--color-blanco);
    opacity: 0; transition: opacity 0.7s ease; display: block;
  }
  .producto.visible { opacity: 1; z-index: 1; }
  .producto .foto { position: absolute; inset: 0; display: grid; place-items: center; background: linear-gradient(135deg, #fbe3e9, var(--color-fondo)); }
  .producto .foto img.real { width: 100%; height: 100%; object-fit: cover; }
  .producto .etiqueta {
    position: absolute; left: 10px; right: 10px; bottom: 10px; border-radius: var(--radio-m); padding: 8px 12px;
    background: rgba(36, 20, 15, 0.82); color: var(--color-blanco); display: flex; justify-content: space-between; gap: 8px;
    font-weight: 600; font-size: var(--tam-s); backdrop-filter: blur(4px);
  }
  .producto .etiqueta b { color: var(--dorado-claro); white-space: nowrap; }
  .cinta {
    position: absolute; top: 12px; left: -4px; z-index: 2; padding: 4px 12px 4px 10px; border-radius: 0 8px 8px 0;
    background: linear-gradient(135deg, var(--dorado-claro), var(--dorado)); color: var(--chocolate-oscuro);
    font-weight: 800; font-size: var(--tam-xs); text-transform: uppercase; letter-spacing: 0.5px;
  }
  .pasos { display: flex; gap: 6px; }
  .pasos span { width: 8px; height: 8px; border-radius: 999px; background: rgba(246, 227, 154, 0.35); transition: width 0.3s, background 0.3s; }
  .pasos span.activo { width: 22px; background: var(--dorado); }

  @media (prefers-reduced-motion: reduce) {
    .destello, .insignia::after { animation: none; }
    .producto { transition: none; }
  }
  @media (max-width: 820px) {
    grid-template-columns: 1fr; padding: var(--esp-5); min-height: 0; gap: var(--esp-4);
    padding-bottom: 64px;   /* espacio para los puntitos del carrusel (adentro, para no engrosar el borde dorado) */
    h2 { font-size: 36px; }
    .vitrina { width: min(200px, 70%); }
    &::before { background: radial-gradient(circle at 80% 70%, rgba(212, 175, 55, 0.3), transparent 50%), linear-gradient(180deg, rgba(36, 20, 15, 0.92), rgba(36, 20, 15, 0.7)); }
  }
`;

/**
 * - v: la vitrina de la pastelería del momento (nombre, slug, foto, direccion, comuna, promedio, totalResenas, productos...).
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
  const nota = Number(v.promedio || 0).toFixed(1).replace('.', ',');
  return (
    <Marco className="marco-dorado">
      <Caja>
        {v.foto && <div className="fondo"><Imagen src={v.foto} alt="" /></div>}
        <span className="destello d1" aria-hidden="true" /><span className="destello d2" aria-hidden="true" />
        <span className="destello d3" aria-hidden="true" /><span className="destello d4" aria-hidden="true" />

        <div className="texto">
          <span className="insignia"><Icono nombre="trofeo" tam={18} />Pastelería del momento</span>
          <h2>{v.nombre}</h2>
          <span className="linea" aria-hidden="true" />
          <div className="datos">
            <Estrellas promedio={v.promedio} total={v.totalResenas} id="banner-momento" />
          </div>
          {v.totalResenas > 0 && (
            <p className="elegida">Elegida por las clientas: <b>{nota} de 5</b> en {v.totalResenas} opiniones</p>
          )}
          {lugar && <span className="direccion"><Icono nombre="ubicacion" tam={16} />{lugar}</span>}
          <div className="acciones">
            <Link className="boton" to={enlacePasteleria(v.slug)}>
              Ver pastelería <Icono carpeta="svg-flechas" nombre="derecha" tam={16} />
            </Link>
            {v.totalProductos > 0 && <Link className="mas" to={enlacePasteleria(v.slug)}>Sus {v.totalProductos} productos</Link>}
          </div>
        </div>

        {productos.length > 0 && (
          <div className="vitrina">
            <div className="productos" aria-live="off">
              <span className="cinta" aria-hidden="true">Sus favoritos</span>
              {productos.map((p, i) => (
                <Link key={p.id} to={enlaceProducto(p)} className={`producto${i === actual ? ' visible' : ''}`}
                      tabIndex={i === actual ? 0 : -1} aria-hidden={i !== actual} aria-label={`${p.nombre}, desde ${pesos(p.precioDesde)}`}>
                  <span className="foto">
                    {p.foto ? <Imagen className="real" src={p.foto} alt="" /> : <Icono carpeta="svg-categorias" nombre={p.icono} tam={120} />}
                  </span>
                  <span className="etiqueta"><span>{p.nombre}</span><b>{pesos(p.precioDesde)}</b></span>
                </Link>
              ))}
            </div>
            {productos.length > 1 && (
              <div className="pasos" aria-hidden="true">
                {productos.map((p, i) => <span key={p.id} className={i === actual ? 'activo' : ''} />)}
              </div>
            )}
          </div>
        )}
      </Caja>
    </Marco>
  );
}
