import { useMemo } from 'react';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import { imagenAvatar, limpiarColores } from '../../utils/avatarColores.js';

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
 * - colores: colores cambiados { "#ORIGINAL": "#NUEVO" } (opcional; se revisan antes de usarlos).
 * - tam: tamaño en píxeles.
 * - alt: texto para lectores de pantalla (vacío si al lado ya está el nombre de la persona).
 */
export default function Avatar({ nombre, colores, tam = 36, alt = '' }) {
  const valido = typeof nombre === 'string' && /^[a-z0-9-]{1,30}$/.test(nombre) ? nombre : 'usuario-11';
  // 1. Solo se quedan los pares de colores válidos
  const limpio = useMemo(() => limpiarColores(colores), [colores]);
  // 2. Sin colores cambiados: el SVG tal cual (se guarda en caché del navegador)
  if (Object.keys(limpio).length === 0) {
    return <Circulo $tam={tam}><Icono carpeta="svg-avatares" nombre={valido} tam={tam} alt={alt} /></Circulo>;
  }
  // 3. Con colores: el mismo dibujo pintado con los colores de la persona
  return (
    <Circulo $tam={tam}>
      <img src={imagenAvatar(valido, limpio)} width={tam} height={tam} alt={alt} aria-hidden={alt ? undefined : true} />
    </Circulo>
  );
}
