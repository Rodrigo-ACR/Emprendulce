import { NavLink, Outlet, Link, useNavigate } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import { useSesion } from '../../hooks/useSesion.jsx';

// Menú lateral para el panel de la pastelería y el del admin.
const MENUS = {
  pasteleria: {
    titulo: 'Mi pastelería',
    items: [
      ['', 'Resumen', 'grafico'],
      ['pedidos', 'Pedidos', 'reloj'],
      ['productos', 'Productos', 'tienda'],
      ['inventario', 'Inventario', 'caja'],
      ['resenas', 'Reseñas', 'favorito'],
      ['tienda', 'Mi tienda', 'editar'],
    ],
    soloApp: ['Producción', 'Merma Cero', 'Ganancias'],
  },
  admin: {
    titulo: 'Admin',
    items: [
      ['', 'Resumen', 'grafico'],
      ['postulaciones', 'Postulaciones', 'check'],
      ['pastelerias', 'Pastelerías', 'tienda'],
      ['reportes', 'Reportes', 'grafico'],
      ['resenas', 'Reseñas', 'favorito'],
      ['portada', 'Portada', 'editar'],
    ],
    soloApp: [],
  },
};

const Marco = styled.div`
  display: grid;
  grid-template-columns: 240px 1fr;
  min-height: 100vh;
  @media (max-width: 860px) { grid-template-columns: 1fr; }
`;
const Lateral = styled.aside`
  background: var(--color-texto);
  color: var(--color-fondo);
  padding: var(--esp-5) var(--esp-4);
  display: flex;
  flex-direction: column;
  gap: var(--esp-1);
  @media (max-width: 860px) { flex-direction: row; overflow-x: auto; padding: var(--esp-3); }
`;
const Item = styled(NavLink)`
  display: flex;
  align-items: center;
  gap: var(--esp-3);
  padding: var(--esp-2) var(--esp-3);
  border-radius: var(--radio-m);
  font-family: var(--fuente-botones);
  font-weight: 600;
  white-space: nowrap;
  &.active { background: var(--color-primario); }
  &:hover:not(.active) { background: rgba(255, 255, 255, 0.08); }
`;
const Bloqueado = styled.span`
  display: flex;
  align-items: center;
  gap: var(--esp-3);
  padding: var(--esp-2) var(--esp-3);
  opacity: 0.5;
  font-family: var(--fuente-botones);
  white-space: nowrap;
`;
const Principal = styled.main`
  padding: var(--esp-6);
  @media (max-width: 720px) { padding: var(--esp-4); }
`;

// Marco de los paneles: menú lateral a la izquierda y la página elegida a la derecha.
// tipo = "pasteleria" o "admin" decide qué menú se muestra.
export default function LayoutPanel({ tipo }) {
  const menu = MENUS[tipo];
  const { salir } = useSesion();
  const ir = useNavigate();
  // Cerrar sesión desde el panel: avisa al servidor y vuelve al inicio de la tienda
  const cerrarSesion = async () => { await salir(); ir('/'); };
  return (
    <Marco>
      <Lateral aria-label={menu.titulo}>
        <Link to="/" style={{ marginBottom: 'var(--esp-4)' }} aria-label="Ir a la tienda">
          <Icono carpeta="svg-logos" nombre="logo-web-oscuro" tam={48} />
        </Link>
        {menu.items.map(([ruta, texto, icono]) => (
          <Item key={ruta} to={ruta} end={ruta === ''}>
            <Icono nombre={icono} tam={20} />
            {texto}
          </Item>
        ))}
        {/* Producción, Merma Cero y Ganancias: con candado, porque viven solo en la app */}
        {menu.soloApp.map((t) => (
          <Bloqueado key={t} title="Esto vive en la app">
            <Icono nombre="candado" tam={18} />
            {t}
          </Bloqueado>
        ))}
        <Item as="button" type="button" onClick={cerrarSesion} style={{ marginTop: 'auto', border: 'none', background: 'none', color: 'inherit', font: 'inherit', cursor: 'pointer' }}>
          <Icono nombre="salir" tam={20} />
          Cerrar sesión
        </Item>
      </Lateral>
      <Principal><Outlet /></Principal>
    </Marco>
  );
}
