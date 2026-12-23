import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import Avatar from '../Avatar/Avatar.jsx';
import { useSesion } from '../../hooks/useSesion.jsx';

const Contenedor = styled.div`
  position: relative;
  flex: none;
`;
const Disparador = styled.button`
  display: flex;
  align-items: center;
  border: none;
  background: none;
  padding: 0;
  border-radius: var(--radio-pildora);
  &:focus-visible { box-shadow: var(--foco); outline: none; }
`;
const Lista = styled.div`
  position: absolute;
  right: 0;
  top: calc(100% + var(--esp-2));
  min-width: 250px;
  max-width: calc(100vw - 2 * var(--esp-4));
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-m);
  box-shadow: var(--sombra-lg);
  padding: var(--esp-2);
  display: flex;
  flex-direction: column;
  z-index: 30;
  .quien { padding: var(--esp-2) var(--esp-3) var(--esp-3); border-bottom: 1px solid var(--color-borde); margin-bottom: var(--esp-2); }
  .quien b { display: block; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .quien small { color: var(--color-texto-suave); }
`;
const Opcion = styled(Link)`
  display: flex;
  align-items: center;
  gap: var(--esp-3);
  padding: var(--esp-2) var(--esp-3);
  border-radius: var(--radio-s);
  border: none;
  background: none;
  font: inherit;
  color: inherit;
  text-align: left;
  white-space: nowrap;
  cursor: pointer;
  &:hover, &:focus-visible { background: var(--color-fondo); outline: none; }
  &.peligro { color: var(--color-error); margin-top: var(--esp-2); border-top: 1px solid var(--color-borde); border-radius: 0 0 var(--radio-s) var(--radio-s); }
`;

// Nombre del rol para mostrar debajo del nombre
const ROLES = { cliente: 'Cliente', pasteleria: 'Pastelería', admin: 'Administración' };

// Menú de la cuenta en la barra superior: Mi cuenta, el panel que le toque según su rol y Cerrar sesión.
// Sin sesión, el ícono lleva directo a Ingresar.
export default function MenuUsuario() {
  const { usuario, salir } = useSesion();
  const [abierto, setAbierto] = useState(false);
  const [saliendo, setSaliendo] = useState(false);
  const caja = useRef(null);
  const ir = useNavigate();

  // Esta parte cierra el menú al tocar afuera o apretar Escape
  useEffect(() => {
    if (!abierto) return undefined;
    const afuera = (e) => { if (caja.current && !caja.current.contains(e.target)) setAbierto(false); };
    const tecla = (e) => { if (e.key === 'Escape') setAbierto(false); };
    document.addEventListener('mousedown', afuera);
    document.addEventListener('keydown', tecla);
    return () => {
      document.removeEventListener('mousedown', afuera);
      document.removeEventListener('keydown', tecla);
    };
  }, [abierto]);

  // Sin sesión: solo el ícono que lleva a Ingresar
  if (!usuario) {
    return (
      <Contenedor>
        <Link to="/ingresar" aria-label="Ingresar"><Icono nombre="usuario" tam={26} /></Link>
      </Contenedor>
    );
  }

  // Cerrar sesión: avisa al servidor (useSesion.salir), cierra el menú y vuelve al inicio
  const cerrarSesion = async () => {
    setSaliendo(true);
    await salir();
    setSaliendo(false);
    setAbierto(false);
    ir('/');
  };

  return (
    <Contenedor ref={caja}>
      <Disparador type="button" aria-label="Menú de mi cuenta" aria-haspopup="menu" aria-expanded={abierto} onClick={() => setAbierto((a) => !a)}>
        {/* El avatar que eligió la persona en "Mis datos" */}
        <Avatar nombre={usuario.avatar?.avatar} colores={usuario.avatar?.colores} tam={32} />
      </Disparador>
      {abierto && (
        <Lista role="menu">
          {/* Quién está conectado */}
          <div className="quien" style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
            <Avatar nombre={usuario.avatar?.avatar} colores={usuario.avatar?.colores} tam={40} />
            <span style={{ display: 'grid' }}>
              <b>{usuario.nombre}</b>
              <small>{ROLES[usuario.rol] || ''}</small>
            </span>
          </div>
          <Opcion role="menuitem" to="/cuenta" onClick={() => setAbierto(false)}>
            <Icono nombre="usuario" tam={18} /> Mi cuenta y pedidos
          </Opcion>
          <Opcion role="menuitem" to="/cuenta?pestana=favoritos" onClick={() => setAbierto(false)}>
            <Icono nombre="corazon" tam={18} /> Mis favoritos
          </Opcion>
          {/* El panel solo aparece para quien tiene ese rol (la API igual lo revisa) */}
          {usuario.rol === 'pasteleria' && (
            <Opcion role="menuitem" to="/panel" onClick={() => setAbierto(false)}>
              <Icono nombre="tienda" tam={18} /> Panel de mi pastelería
            </Opcion>
          )}
          {usuario.rol === 'admin' && (
            <Opcion role="menuitem" to="/admin" onClick={() => setAbierto(false)}>
              <Icono nombre="grafico" tam={18} /> Panel de administración
            </Opcion>
          )}
          <Opcion as="button" type="button" role="menuitem" className="peligro" onClick={cerrarSesion} disabled={saliendo}>
            <Icono nombre="salir" tam={18} /> {saliendo ? 'Cerrando sesión...' : 'Cerrar sesión'}
          </Opcion>
        </Lista>
      )}
    </Contenedor>
  );
}
