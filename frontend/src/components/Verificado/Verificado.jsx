import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

// Sello de pastelería verificada: el check y la palabra "Verificado".
const Sello = styled.span`
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: var(--tam-xs);
  font-weight: 600;
  color: var(--color-exito);
`;

export default function Verificado() {
  return <Sello><Icono nombre="verificado" tam={16} />Verificado</Sello>;
}
