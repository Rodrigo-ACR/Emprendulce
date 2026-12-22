import { Link } from 'react-router-dom';
import styled from 'styled-components';
import CintaInfinita from '../CintaInfinita/CintaInfinita.jsx';
import Icono from '../Icono/Icono.jsx';
import { enlacePasteleria } from '../../utils/enlaces.js';

// Tarjeta: la foto de la pastelería de fondo y el texto sobre un vidrio esmerilado (glass)
const Tarjeta = styled(Link)`
  position: relative;
  display: block;
  width: 300px;
  height: 200px;
  border-radius: var(--radio-xl);
  overflow: hidden;
  color: var(--color-blanco);
  background: ${(p) => p.$fondo};
  box-shadow: 0 10px 26px rgba(90, 58, 46, 0.18);
  transition: transform 0.25s, box-shadow 0.25s;
  &:hover, &:focus-visible { transform: translateY(-4px); box-shadow: 0 16px 34px rgba(90, 58, 46, 0.26); outline: none; }
  &:focus-visible { box-shadow: var(--foco), 0 16px 34px rgba(90, 58, 46, 0.26); }
  .foto { position: absolute; inset: 0; width: 100%; height: 100%; object-fit: cover; }
  .dibujo { position: absolute; inset: 0; display: grid; place-items: start center; padding-top: var(--esp-4); opacity: 0.9; }
  .vidrio {
    position: absolute; left: var(--esp-3); right: var(--esp-3); bottom: var(--esp-3);
    padding: var(--esp-3) var(--esp-4);
    border-radius: var(--radio-l);
    background: rgba(255, 255, 255, 0.18);
    border: 1px solid rgba(255, 255, 255, 0.45);
    backdrop-filter: blur(14px) saturate(160%);
    -webkit-backdrop-filter: blur(14px) saturate(160%);
    text-shadow: 0 1px 6px rgba(60, 30, 20, 0.55);
  }
  .nombre { display: flex; align-items: center; gap: 6px; font-family: var(--fuente-marca); font-size: 20px; line-height: 1.2; }
  .sello {
    display: inline-flex; align-items: center; gap: 4px; margin-top: 4px;
    padding: 1px 8px 1px 4px; border-radius: var(--radio-pildora);
    background: rgba(255, 255, 255, 0.9); color: var(--color-exito); font-size: 12px; font-weight: 700; text-shadow: none;
  }
  .datos { display: flex; gap: var(--esp-3); font-size: 13px; margin-top: 4px; opacity: 0.95; }
  @media (max-width: 480px) { width: 250px; height: 180px; }
`;

// Fondos de color para las pastelerías que todavía no suben foto (uno distinto por pastelería, siempre el mismo)
const FONDOS = [
  'linear-gradient(135deg, #E8708A, #F4C95D)',
  'linear-gradient(135deg, #7CC6B0, #5BA55B)',
  'linear-gradient(135deg, #9C6750, #E8708A)',
  'linear-gradient(135deg, #F4C95D, #7CC6B0)',
];
const fondoDe = (slug) => FONDOS[[...slug].reduce((n, c) => n + c.charCodeAt(0), 0) % FONDOS.length];

// Una tarjeta. "copia" = la segunda vuelta de la cinta: se esconde de lectores de pantalla y del teclado
function TarjetaPasteleriaGlass({ p, copia }) {
  return (
      <Tarjeta to={enlacePasteleria(p.slug)} $fondo={fondoDe(p.slug)} tabIndex={copia ? -1 : undefined}
        aria-label={copia ? undefined : `${p.nombre}, ${p.comuna}`}>
        {p.foto
          ? <img className="foto" src={p.foto} alt="" loading="lazy" decoding="async" onError={(e) => { e.currentTarget.style.display = 'none'; }} />
          : <span className="dibujo"><Icono nombre="tienda" tam={84} /></span>}
        <span className="vidrio">
          <span className="nombre">{p.nombre}</span>
          {p.verificada && <span className="sello"><Icono nombre="verificado" tam={14} />Verificada</span>}
          <span className="datos">
            <span>{p.comuna}</span>
            {p.totalResenas > 0 && <span>{p.promedio.toFixed(1)} estrellas</span>}
            {p.distanciaKm != null && <span>a {p.distanciaKm} km</span>}
          </span>
        </span>
      </Tarjeta>
  );
}

/** Carrusel infinito de pastelerías: se mueve solo y se detiene al pasar el mouse o al llegar con el teclado. */
export default function CarruselPastelerias({ pastelerias }) {
  return (
    <CintaInfinita items={pastelerias} clave={(p) => p.slug} etiqueta="Pastelerías de Emprendulce" segundosPorItem={5}
      dibujar={(p, copia) => <TarjetaPasteleriaGlass p={p} copia={copia} />} />
  );
}
