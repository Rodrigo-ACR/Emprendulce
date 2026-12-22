import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import Boton from '../Boton/Boton.jsx';

// Mensaje para cuando no hay resultados o algo falló, con botón opcional para reintentar.
const Caja = styled.div`
  display: grid;
  justify-items: center;
  gap: var(--esp-2);
  padding: var(--esp-6) var(--esp-4);
  text-align: center;
  color: var(--color-texto-suave);
`;

export default function Estado({ icono = 'pastel', texto, alReintentar }) {
  return (
    <Caja role="status">
      <Icono carpeta="svg-categorias" nombre={icono} tam={72} />
      <p style={{ margin: 0 }}>{texto}</p>
      {alReintentar && <Boton variante="contorno" onClick={alReintentar}>Reintentar</Boton>}
    </Caja>
  );
}
