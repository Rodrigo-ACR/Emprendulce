import { useState } from 'react';
import { Link, NavLink, useNavigate } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import MenuUsuario from '../MenuUsuario/MenuUsuario.jsx';
import { useCarrito } from '../../hooks/useCarrito.jsx';

const Barra = styled.header`
  background: var(--color-blanco);
  border-bottom: 1px solid var(--color-borde);
  position: sticky;
  top: 0;
  z-index: 20;
`;
const Contenido = styled.div`
  max-width: var(--ancho-contenido);
  margin: 0 auto;
  padding: 0 var(--esp-5);
  height: var(--alto-barra);
  display: flex;
  align-items: center;
  gap: var(--esp-4);
  @media (max-width: 720px) { padding: 0 var(--esp-4); gap: var(--esp-2); }
`;
const Logo = styled(Link)`
  display: flex;
  align-items: center;
  gap: var(--esp-2);
  font-family: var(--fuente-marca);
  font-size: 26px;
  color: var(--color-primario);
  flex: none;
  @media (max-width: 720px) { span { display: none; } img { width: 40px; height: 40px; } }
`;
const Buscador = styled.form`
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: var(--esp-2);
  background: var(--color-fondo);
  border: 1.5px solid var(--color-borde);
  border-radius: var(--radio-pildora);
  padding: 0 var(--esp-4);
  height: 44px;
  &:focus-within { border-color: var(--color-primario); box-shadow: var(--foco); }
  input { flex: 1; border: none; background: none; outline: none; min-width: 0; }
`;
const Accion = styled(Link)`
  flex: none;
  position: relative;
  .burbuja {
    position: absolute; top: -6px; right: -8px; min-width: 18px; height: 18px; border-radius: 9px; padding: 0 5px;
    background: var(--color-primario); color: var(--color-blanco); font-size: 11px; font-weight: 700; display: grid; place-items: center;
  }
`;
const Enlace = styled(NavLink)`
  font-family: var(--fuente-botones);
  font-weight: 600;
  padding: var(--esp-2);
  border-radius: var(--radio-s);
  white-space: nowrap;
  &.active, &:hover { background: var(--color-fondo); }
  @media (max-width: 900px) { display: none; }
`;

// Barra superior: logo, buscador, enlaces, cuenta y carrito.
export default function Navbar() {
  const [texto, setTexto] = useState('');
  const ir = useNavigate();
  const { unidades } = useCarrito();

  // Al presionar Enter en el buscador: corta el texto a 80 letras y va a la página de resultados.
  // encodeURIComponent evita que caracteres raros rompan la dirección.
  const buscar = (e) => {
    e.preventDefault();
    const q = texto.trim().slice(0, 80);
    if (q) ir(`/buscar?q=${encodeURIComponent(q)}`);
  };

  return (
    <Barra>
      <Contenido>
        <Logo to="/" aria-label="Emprendulce, ir al inicio">
          <Icono carpeta="svg-logos" nombre="logo-web-claro" tam={52} />
          <span>Emprendulce</span>
        </Logo>
        <Buscador role="search" onSubmit={buscar}>
          <Icono nombre="buscar" tam={18} />
          <label htmlFor="buscar" className="solo-lector">Buscar</label>
          <input id="buscar" value={texto} onChange={(e) => setTexto(e.target.value)} placeholder="Busca tortas, kuchenes o pastelerías" maxLength={80} />
        </Buscador>
        <Enlace to="/packs">Packs sorpresa</Enlace>
        <Enlace to="/postula">Postula tu pastelería</Enlace>
        {/* Con sesión abre el menú (Mi cuenta, panel y Cerrar sesión); sin sesión lleva a Ingresar */}
        <MenuUsuario />
        <Accion to="/carrito" aria-label={`Carrito, ${unidades} productos`}>
          <Icono nombre="carrito" tam={26} />
          {/* Burbuja con la cantidad de productos */}
          {unidades > 0 && <span className="burbuja">{unidades}</span>}
        </Accion>
      </Contenido>
    </Barra>
  );
}
