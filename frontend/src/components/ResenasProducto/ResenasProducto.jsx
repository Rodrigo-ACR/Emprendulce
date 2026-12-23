import styled from 'styled-components';
import Estrellas from '../Estrellas/Estrellas.jsx';
import ReportarResena from '../ReportarResena/ReportarResena.jsx';
import FilaDeslizable from '../FilaDeslizable/FilaDeslizable.jsx';
import Avatar from '../Avatar/Avatar.jsx';
import Icono from '../Icono/Icono.jsx';
import { emocion } from '../../utils/emoticones.js';
import RespuestaPasteleria from '../RespuestaPasteleria/RespuestaPasteleria.jsx';

/*
 * Comentarios de un producto en su página.
 * - A la izquierda: el promedio grande, las estrellas y cuántas opiniones tiene.
 * - A la derecha: las últimas opiniones en un carrusel de una fila, con el avatar de quien la escribió
 *   y la carita según sus estrellas (Muy malo, Malo, Normal, Muy rico, ¡Increíble!).
 */
const Caja = styled.div`
  display: grid;
  grid-template-columns: 220px 1fr;
  gap: var(--esp-5);
  align-items: start;
  min-width: 0;
  > * { min-width: 0; }   /* deja que el carrusel se achique dentro de su columna */

  .resumen {
    background: var(--color-blanco);
    border: 1px solid var(--color-borde);
    border-radius: var(--radio-l);
    padding: var(--esp-4);
    display: grid;
    gap: var(--esp-2);
    justify-items: center;
    text-align: center;
  }
  .nota { font-family: var(--fuente-titulos); font-size: 52px; line-height: 1; }
  .cuantas { color: var(--color-texto-suave); font-size: var(--tam-s); margin: 0; }

  .opinion {
    background: var(--color-blanco);
    border: 1px solid var(--color-borde);
    border-radius: var(--radio-l);
    padding: var(--esp-4);
    display: grid;
    gap: var(--esp-2);
    align-content: start;
    height: 100%;
  }
  .quien { display: flex; align-items: center; gap: var(--esp-2); }
  .nota-cara { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
  .nota-cara span { font-size: var(--tam-s); font-weight: 600; color: var(--color-texto-suave); }
  .quien b { display: block; font-size: var(--tam-s); }
  .quien small { color: var(--color-texto-suave); font-size: var(--tam-xs); }
  .opinion p { margin: 0; font-size: var(--tam-s); }
  .pie { display: flex; justify-content: flex-end; }

  @media (max-width: 720px) {
    grid-template-columns: 1fr;
    .resumen { grid-template-columns: auto 1fr; justify-items: start; text-align: left; align-items: center; }
    .nota { font-size: 40px; grid-row: span 2; }
  }
`;

/** - r: { promedio, total, ultimas: [{ id, estrellas, texto, autora, fecha }] } */
export default function ResenasProducto({ r }) {
  if (!r) return null;
  if (r.total === 0) {
    return <p style={{ margin: 0, color: 'var(--color-texto-suave)' }}>Este producto todavía no tiene opiniones. Si lo pruebas, ¡cuéntanos qué te pareció!</p>;
  }
  return (
    <Caja>
      {/* Resumen: promedio y cantidad */}
      <div className="resumen">
        <span className="nota">{Number(r.promedio).toFixed(1).replace('.', ',')}</span>
        <Estrellas promedio={r.promedio} id="prod-prom" />
        <p className="cuantas">{r.total === 1 ? '1 opinión' : `${r.total} opiniones`}</p>
      </div>
      {/* Las últimas opiniones. React escapa el texto: una reseña con <script> se ve como texto */}
      <FilaDeslizable etiqueta="Opiniones del producto" ancho="290px" anchoCelular="82%" espacio="var(--esp-3)" bordes="derecha">
        {r.ultimas.map((o, i) => (
          <article className="opinion" key={o.id || i}>
            <div className="quien">
              <Avatar nombre={o.avatar} colores={o.colores} tam={36} />
              <span><b>{o.autora}</b><small>{o.fecha}</small></span>
            </div>
            <div className="nota-cara">
              <Estrellas promedio={o.estrellas} id={`op-${i}`} />
              <Icono carpeta="svg-emoticones" nombre={emocion(o.estrellas).cara} tam={22} />
              <span>{emocion(o.estrellas).nota}</span>
            </div>
            {o.texto && <p>{o.texto}</p>}
            <RespuestaPasteleria texto={o.respuesta} />
            <div className="pie"><ReportarResena id={o.id} /></div>
          </article>
        ))}
      </FilaDeslizable>
    </Caja>
  );
}
