import styled, { css } from 'styled-components';

// Colores de cada tipo de botón: primario (frutilla), contorno, peligro (rojo) y texto (solo letras).
const variantes = {
  primario: css`
    background: var(--color-primario);
    color: var(--color-blanco);
    &:hover:not(:disabled) { background: var(--color-primario-hover); }
  `,
  contorno: css`
    background: transparent;
    border-color: var(--color-texto);
    color: var(--color-texto);
    &:hover:not(:disabled) { background: var(--color-texto); color: var(--color-fondo); }
  `,
  peligro: css`
    background: var(--color-error);
    color: var(--color-blanco);
  `,
  texto: css`
    background: none;
    color: var(--color-primario);
    padding: 0 4px;
  `,
};

// Forma base del botón: tamaño normal o grande, ancho completo opcional y aspecto apagado si está desactivado.
const Estilo = styled.button`
  font-family: var(--fuente-botones);
  font-weight: 600;
  font-size: ${(p) => (p.$grande ? 'var(--tam-l)' : 'var(--tam-m)')};
  height: ${(p) => (p.$grande ? '52px' : '42px')};
  padding: 0 ${(p) => (p.$grande ? '28px' : '20px')};
  border: 2px solid transparent;
  border-radius: var(--radio-s);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: var(--esp-2);
  width: ${(p) => (p.$ancho ? '100%' : 'auto')};
  transition: background 0.2s, color 0.2s;
  ${(p) => variantes[p.$variante]}
  &:disabled { opacity: 0.5; cursor: default; }
`;

// Botón reutilizable. Recibe la variante y el tamaño, y pasa el resto (onClick, disabled...) al <button>.
export default function Boton({ variante = 'primario', grande, ancho, type = 'button', children, ...resto }) {
  return (
    <Estilo type={type} $variante={variante} $grande={grande} $ancho={ancho} {...resto}>
      {children}
    </Estilo>
  );
}
