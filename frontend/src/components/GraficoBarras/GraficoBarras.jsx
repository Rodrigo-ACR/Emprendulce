import { useState } from 'react';
import styled from 'styled-components';

// Gráfico de barras de UNA serie (por eso un solo color y sin leyenda).
// - Barras finas con la punta redondeada y separación entre ellas.
// - Al pasar el mouse (o el dedo) aparece un recuadro con el dato.
// - Debajo hay una tabla oculta con los mismos datos para lectores de pantalla.
const Marco = styled.figure`
  margin: 0;
  position: relative;
  figcaption { font-family: var(--fuente-botones); font-weight: 700; margin-bottom: var(--esp-3); }
  .zona { display: grid; grid-template-columns: repeat(${(p) => p.$n}, minmax(0, 1fr)); gap: 2px; align-items: end; height: ${(p) => p.$alto}px;
          border-bottom: 1px solid var(--color-borde); position: relative; }
  .guia { position: absolute; left: 0; right: 0; border-top: 1px dashed var(--color-borde); pointer-events: none; }
  .guia span { position: absolute; left: 0; top: -16px; font-size: 11px; color: var(--color-texto-suave); background: var(--color-blanco); padding-right: 4px; }
  .col { height: 100%; display: flex; align-items: flex-end; justify-content: center; cursor: default; }
  .barra { width: min(28px, 70%); background: ${(p) => p.$color}; border-radius: 4px 4px 0 0; min-height: 2px; transition: opacity .15s; }
  .col:hover .barra, .col:focus .barra { opacity: .8; }
  .col:focus { outline: none; }
  .col:focus-visible .barra { outline: 2px solid var(--color-texto); outline-offset: 2px; }
  .etiquetas { display: grid; grid-template-columns: repeat(${(p) => p.$n}, minmax(0, 1fr)); gap: 2px; margin-top: 6px; }
  .etiquetas span { font-size: 11px; color: var(--color-texto-suave); text-align: center; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .tip { position: absolute; transform: translate(-50%, -100%); background: var(--color-texto); color: var(--color-blanco); padding: 6px 10px;
         border-radius: var(--radio-s); font-size: var(--tam-xs); white-space: nowrap; pointer-events: none; z-index: 2; }
  .sr { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
`;

/**
 * datos: [{ etiqueta, valor }], formato: función para mostrar el valor (por ejemplo, en pesos).
 * color: el de la marca por defecto. alto: alto de la zona de barras.
 */
export default function GraficoBarras({ titulo, datos, formato = (v) => v, color = 'var(--color-primario)', alto = 180 }) {
  const [tip, setTip] = useState(null);   // { x, y, texto }
  const maximo = Math.max(1, ...datos.map((d) => d.valor));

  // Muestra el recuadro sobre la barra elegida
  const mostrar = (e, d) => {
    const caja = e.currentTarget.getBoundingClientRect();
    const padre = e.currentTarget.closest('figure').getBoundingClientRect();
    const altoBarra = (d.valor / maximo) * alto;
    setTip({ x: caja.left - padre.left + caja.width / 2, y: caja.bottom - padre.top - altoBarra - 6, texto: `${d.etiqueta}: ${formato(d.valor)}` });
  };

  return (
    <Marco $n={datos.length} $alto={alto} $color={color} onMouseLeave={() => setTip(null)}>
      {titulo && <figcaption>{titulo}</figcaption>}
      <div className="zona" aria-hidden="true">
        {/* Una línea guía en el valor más alto, con su número */}
        <div className="guia" style={{ top: 0 }}><span>{formato(maximo)}</span></div>
        {datos.map((d) => (
          <div key={d.etiqueta} className="col" tabIndex={0} onMouseEnter={(e) => mostrar(e, d)} onFocus={(e) => mostrar(e, d)} onBlur={() => setTip(null)}>
            <div className="barra" style={{ height: `${(d.valor / maximo) * 100}%` }} />
          </div>
        ))}
      </div>
      <div className="etiquetas" aria-hidden="true">{datos.map((d) => <span key={d.etiqueta}>{d.etiqueta}</span>)}</div>
      {tip && <div className="tip" style={{ left: tip.x, top: tip.y }}>{tip.texto}</div>}
      {/* Los mismos datos en tabla, para lectores de pantalla */}
      <table className="sr">
        <caption>{titulo}</caption>
        <tbody>{datos.map((d) => <tr key={d.etiqueta}><th scope="row">{d.etiqueta}</th><td>{formato(d.valor)}</td></tr>)}</tbody>
      </table>
    </Marco>
  );
}
