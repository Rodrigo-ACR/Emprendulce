import { useEffect, useRef, useState } from 'react';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import BannerPortada from '../BannerPortada/BannerPortada.jsx';
import BannerMomento from './BannerMomento.jsx';
import BannerPropio from './BannerPropio.jsx';

/*
 * Carrusel de banners de arriba de la portada.
 * - Muestra los banners activos en el orden que eligió el admin: principal, pastelería del momento y propios.
 * - Todos ocupan el mismo lugar (uno encima de otro) y cambian con un fundido: así la página no salta de alto.
 * - Pasa solo cada 6 segundos; se detiene con el mouse encima o con el teclado dentro.
 *   Si la persona pidió menos movimiento, no pasa solo (usa las flechas o los puntitos).
 * - Con un solo banner no hay flechas ni puntitos.
 */
const Caja = styled.section`
  position: relative;
  .capas { display: grid; }
  /* Todos en la misma celda: la fila mide lo que el más alto, y cada banner se estira a ese alto (no salta al cambiar) */
  .capa { grid-area: 1 / 1; display: grid; opacity: 0; visibility: hidden; transition: opacity 0.6s ease, visibility 0s linear 0.6s; }
  .capa.visible { opacity: 1; visibility: visible; transition: opacity 0.6s ease, visibility 0s; }
  .capa > * { height: 100%; }
  @media (prefers-reduced-motion: reduce) { .capa, .capa.visible { transition: none; } }

  /* Controles abajo al centro: flecha, puntitos, flecha (así no tapan el contenido del banner) */
  .controles {
    position: absolute; left: 50%; bottom: 12px; transform: translateX(-50%); z-index: 3;
    display: flex; align-items: center; gap: 10px; padding: 4px 6px; border-radius: 999px; background: rgba(255, 255, 255, 0.55);
    backdrop-filter: blur(4px);
  }
  .flecha {
    width: 30px; height: 30px; border-radius: 50%; border: none; background: var(--color-blanco); box-shadow: var(--sombra);
    display: grid; place-items: center; cursor: pointer;
  }
  .flecha:focus-visible { outline: 2px solid var(--color-primario); }
  .puntos { display: flex; justify-content: center; gap: 8px; }
  .punto { width: 9px; height: 9px; border-radius: 999px; border: none; padding: 0; background: rgba(255, 255, 255, 0.7); box-shadow: 0 0 0 1px rgba(90, 58, 46, 0.25); cursor: pointer; transition: width 0.2s; }
  .punto.activo { width: 28px; background: var(--color-primario); }
  .punto:focus-visible { outline: 2px solid var(--color-blanco); outline-offset: 2px; }
  @media (max-width: 820px) {
    .flecha { display: none; }
    .controles { padding: 6px 10px; }
    /* En celular, cada banner deja espacio abajo para los puntitos (así no tapan los botones) */
    &.con-controles .capas .capa > *:not(.marco-dorado) { padding-bottom: 56px; }
  }
`;

const CADA = 6000;   // milisegundos entre un banner y otro

/**
 * - banners: los activos, en orden ({ id, tipo, foto, ajuste, titulo, texto, boton, enlace, posicion }).
 * - momento: la vitrina de la pastelería del momento (para el banner "momento").
 * - children: el texto del banner principal.
 */
export default function BannerCarrusel({ banners, momento, children }) {
  // Esta parte deja solo los que se pueden mostrar (el del momento necesita su pastelería)
  const lista = (banners?.length ? banners : [{ id: 'principal', tipo: 'principal' }])
    .filter((b) => b.tipo !== 'momento' || momento);
  const [actual, setActual] = useState(0);
  const [pausa, setPausa] = useState(false);
  const caja = useRef(null);
  const total = lista.length;

  // Pasa solo, salvo con pausa, con un solo banner o si se pidió menos movimiento
  useEffect(() => {
    if (pausa || total < 2) return undefined;
    if (window.matchMedia?.('(prefers-reduced-motion: reduce)').matches) return undefined;
    const reloj = setTimeout(() => setActual((n) => (n + 1) % total), CADA);
    return () => clearTimeout(reloj);
  }, [actual, pausa, total]);
  // Si cambia la cantidad (por ejemplo, el admin apagó uno), vuelve al primero
  useEffect(() => { setActual(0); }, [total]);

  const ir = (n) => setActual(((n % total) + total) % total);
  // La pausa se quita solo si el foco salió del carrusel (no al pasar de un botón a otro adentro)
  const alSalirFoco = (e) => { if (!caja.current?.contains(e.relatedTarget)) setPausa(false); };

  return (
    <Caja ref={caja} className={total > 1 ? 'con-controles' : ''} aria-roledescription="carrusel" aria-label="Novedades de Emprendulce"
          onMouseEnter={() => setPausa(true)} onMouseLeave={() => setPausa(false)}
          onFocus={() => setPausa(true)} onBlur={alSalirFoco}>
      <div className="capas">
        {lista.map((b, i) => (
          <div key={b.id} className={`capa${i === actual ? ' visible' : ''}`} aria-hidden={i !== actual}
               role="group" aria-roledescription="banner" aria-label={`${i + 1} de ${total}`}>
            {b.tipo === 'principal' && <BannerPortada foto={b.foto} ajuste={b.ajuste}>{children}</BannerPortada>}
            {b.tipo === 'momento' && <BannerMomento v={momento} activo={i === actual} />}
            {b.tipo === 'propio' && <BannerPropio b={b} />}
          </div>
        ))}
      </div>
      {total > 1 && (
        <div className="controles">
          <button type="button" className="flecha izq" onClick={() => ir(actual - 1)} aria-label="Banner anterior">
            <Icono carpeta="svg-flechas" nombre="izquierda" tam={16} />
          </button>
          <div className="puntos" role="group" aria-label="Elegir banner">
            {lista.map((b, i) => (
              <button key={b.id} type="button" className={`punto${i === actual ? ' activo' : ''}`} onClick={() => ir(i)}
                      aria-label={`Ver banner ${i + 1} de ${total}`} aria-current={i === actual ? 'true' : undefined} />
            ))}
          </div>
          <button type="button" className="flecha der" onClick={() => ir(actual + 1)} aria-label="Banner siguiente">
            <Icono carpeta="svg-flechas" nombre="derecha" tam={16} />
          </button>
        </div>
      )}
    </Caja>
  );
}
