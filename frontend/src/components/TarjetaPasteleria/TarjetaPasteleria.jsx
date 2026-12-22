import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import Estrellas from '../Estrellas/Estrellas.jsx';
import Verificado from '../Verificado/Verificado.jsx';

// Tarjeta de una pastelería (portada y "cerca de ti").
const Tarjeta = styled(Link)`
  display: flex;
  gap: var(--esp-3);
  align-items: center;
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-l);
  padding: var(--esp-3) var(--esp-4);
  transition: box-shadow 0.15s;
  &:hover { box-shadow: var(--sombra); }
  .ico { width: 56px; height: 56px; border-radius: 50%; background: var(--color-fondo); display: grid; place-items: center; flex: none; }
  h3 { font-size: var(--tam-m); display: flex; gap: 6px; align-items: center; flex-wrap: wrap; }
  p { margin: 0; font-size: var(--tam-s); color: var(--color-texto-suave); }
`;

export default function TarjetaPasteleria({ p }) {
  return (
    <Tarjeta to={`/p/${p.slug}`}>
      <div className="ico"><Icono nombre="tienda" tam={32} /></div>
      <div>
        <h3>{p.nombre} {p.verificada && <Verificado />}</h3>
        <Estrellas promedio={p.promedio} total={p.totalResenas} id={`pa-${p.slug}`} />
        <p>{p.comuna}{p.distanciaKm != null && `, a ${String(p.distanciaKm).replace('.', ',')} km`}, {p.productos} {p.productos === 1 ? 'producto' : 'productos'}</p>
      </div>
    </Tarjeta>
  );
}
