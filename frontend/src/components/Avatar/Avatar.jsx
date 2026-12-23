import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

// Círculo con el avatar (el ícono de perfil) de una persona. Si el nombre no existe, se ve el de siempre.
const Circulo = styled.span`
  width: ${(p) => p.$tam}px;
  height: ${(p) => p.$tam}px;
  border-radius: 50%;
  background: var(--color-portada);
  display: inline-grid;
  place-items: center;
  overflow: hidden;
  flex: none;
  img { width: 100%; height: 100%; }
`;

/**
 * - nombre: avatar elegido (por ejemplo "usuario-07" o "chef-mujer").
 * - tam: tamaño en píxeles.
 * - alt: texto para lectores de pantalla (vacío si al lado ya está el nombre de la persona).
 */
export default function Avatar({ nombre, tam = 36, alt = '' }) {
  const valido = typeof nombre === 'string' && /^[a-z0-9-]{1,30}$/.test(nombre) ? nombre : 'usuario-11';
  return <Circulo $tam={tam}><Icono carpeta="svg-avatares" nombre={valido} tam={tam} alt={alt} /></Circulo>;
}
