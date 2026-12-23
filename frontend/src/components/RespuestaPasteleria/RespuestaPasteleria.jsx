import styled from 'styled-components';

// Cajita bajo una reseña con lo que contestó la pastelería (borde a la izquierda, como una respuesta)
const Caja = styled.div`
  margin-top: var(--esp-2);
  border-left: 3px solid var(--color-primario);
  background: var(--color-fondo);
  border-radius: 0 var(--radio-m) var(--radio-m) 0;
  padding: 6px 10px;
  font-size: var(--tam-s);
  b { display: block; font-family: var(--fuente-botones); font-size: var(--tam-xs); color: var(--color-primario); }
  p { margin: 2px 0 0; white-space: pre-line; }
`;

/**
 * - texto: la respuesta (si no hay, no muestra nada).
 * - nombre: de quién es la respuesta (por defecto "la pastelería").
 * React escapa el texto: aunque alguien escriba HTML, se ve como texto.
 */
export default function RespuestaPasteleria({ texto, nombre }) {
  if (!texto) return null;
  return (
    <Caja>
      <b>Respuesta de {nombre || 'la pastelería'}</b>
      <p>{texto}</p>
    </Caja>
  );
}
