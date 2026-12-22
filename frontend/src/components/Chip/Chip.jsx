import styled, { css } from 'styled-components';

// Etiqueta chica: "Vegano", "Sin gluten", alérgenos, filtros activos.
// tipo: normal | vegano | aviso | activo
const tipos = {
  normal: css`background: var(--color-fondo); color: var(--color-texto); border-color: var(--color-borde);`,
  vegano: css`background: var(--color-vegano-fondo); color: var(--color-vegano); border-color: transparent;`,
  aviso: css`background: var(--color-aviso-fondo); color: var(--color-texto); border-color: transparent;`,
  activo: css`background: var(--color-primario); color: var(--color-blanco); border-color: var(--color-primario);`,
};

const Estilo = styled.span`
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 10px;
  border-radius: var(--radio-pildora);
  border: 1px solid;
  font-size: var(--tam-xs);
  font-weight: 600;
  white-space: nowrap;
  ${(p) => tipos[p.$tipo] || tipos.normal}
`;

export default function Chip({ tipo = 'normal', children, ...resto }) {
  return <Estilo $tipo={tipo} {...resto}>{children}</Estilo>;
}
