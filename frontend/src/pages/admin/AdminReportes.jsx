import { useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import GraficoBarras from '../../components/GraficoBarras/GraficoBarras.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { comisionesAdmin } from '../../services/reportes.js';
import { pesos } from '../../utils/formato.js';

const PERIODOS = [['semana', 'Esta semana'], ['mes', 'Este mes'], ['anio', 'Este año']];

const Marco = styled.div`
  display: grid;
  gap: var(--esp-4);
  h1 { font-size: 30px; }
  .barra { display: flex; gap: var(--esp-2); flex-wrap: wrap; align-items: center; }
  .barra button[aria-pressed='true'] { background: var(--color-texto); color: var(--color-blanco); border-color: var(--color-texto); }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); }
  .caja h2 { font-family: var(--fuente-botones); font-size: var(--tam-m); margin-bottom: var(--esp-3); }
  .dos { display: grid; grid-template-columns: minmax(0, 1.3fr) minmax(0, 1fr); gap: var(--esp-4); }
  table { width: 100%; border-collapse: collapse; font-size: var(--tam-s); }
  th { text-align: left; color: var(--color-texto-suave); font-weight: 600; padding-bottom: 6px; }
  th.n, td.n { text-align: right; }
  td { padding: 8px 0; border-top: 1px solid var(--color-borde); }
  tfoot td { font-weight: 700; }
  .cat { display: grid; grid-template-columns: 120px minmax(0, 1fr) 48px; gap: var(--esp-2); align-items: center; font-size: var(--tam-s); margin-bottom: 8px; }
  .cat .fondo { height: 12px; border-radius: 0 4px 4px 0; background: var(--color-primario); }
  @media (max-width: 900px) { .dos { grid-template-columns: minmax(0, 1fr); } }
`;

// Arma un CSV (se abre en Excel) con las comisiones del periodo y lo descarga
function exportar(d) {
  const filas = [['Pastelería', 'Pedidos', 'Ventas', 'Comisión', 'A pagar'],
    ...d.pastelerias.map((p) => [p.nombre, p.pedidos, p.ventas, p.comision, p.a_pagar]),
    ['Total', '', d.totales.ventas, d.totales.comision, d.totales.aPagar]];
  // Comillas dobles alrededor de cada dato y punto y coma (Excel en español lo abre en columnas)
  const csv = filas.map((f) => f.map((x) => `"${String(x).replace(/"/g, '""')}"`).join(';')).join('\r\n');
  const url = URL.createObjectURL(new Blob(['\uFEFF' + csv], { type: 'text/csv;charset=utf-8' }));
  const a = document.createElement('a');
  a.href = url;
  a.download = `comisiones-${d.periodo}.csv`;
  a.click();
  URL.revokeObjectURL(url);
}

export default function AdminReportes() {
  const [periodo, setPeriodo] = useState('mes');
  const { datos: d, error, cargando, recargar } = useDatos(() => comisionesAdmin(periodo), [periodo]);

  return (
    <Marco>
      <h1>Reportes y comisiones</h1>
      <div className="barra" role="group" aria-label="Periodo">
        {PERIODOS.map(([id, texto]) => <Boton key={id} variante="contorno" aria-pressed={periodo === id} onClick={() => setPeriodo(id)}>{texto}</Boton>)}
        {d && <Boton variante="texto" onClick={() => exportar(d)} disabled={!d.pastelerias.length} style={{ marginLeft: 'auto' }}>Exportar a Excel (CSV)</Boton>}
      </div>
      {cargando && !d ? <Cargando /> : error ? <Estado texto={error.message} alReintentar={recargar} /> : (
        <>
          <div className="dos">
            <div className="caja">
              {d.pastelerias.length
                ? <GraficoBarras titulo="Comisión por pastelería" datos={d.pastelerias.slice(0, 8).map((p) => ({ etiqueta: p.nombre, valor: Number(p.comision) }))} formato={pesos} />
                : <p style={{ margin: 0 }}>No hay ventas en este periodo.</p>}
            </div>
            <div className="caja">
              <h2>Ventas por categoría</h2>
              {d.categorias.length === 0 ? <p style={{ margin: 0 }}>Sin ventas todavía.</p> : d.categorias.map((c) => (
                <div className="cat" key={c.categoria} title={`${c.categoria}: ${pesos(c.ventas)}`}>
                  <span>{c.categoria}</span>
                  <span className="fondo" style={{ width: `${Math.max(2, c.porcentaje)}%` }} />
                  <b>{c.porcentaje} %</b>
                </div>
              ))}
            </div>
          </div>
          <div className="caja">
            <h2>Pagos a pastelerías</h2>
            <p style={{ marginTop: 0, color: 'var(--color-texto-suave)', fontSize: 14 }}>A pagar = ventas de productos menos la comisión, más el despacho (que es de la pastelería).</p>
            {d.pastelerias.length === 0 ? <p style={{ margin: 0 }}>No hay ventas en este periodo.</p> : (
              <table>
                <thead><tr><th>Pastelería</th><th className="n">Pedidos</th><th className="n">Ventas</th><th className="n">Comisión</th><th className="n">A pagar</th></tr></thead>
                <tbody>{d.pastelerias.map((p) => (
                  <tr key={p.slug}><td><Link to={`/p/${p.slug}`}>{p.nombre}</Link></td><td className="n">{p.pedidos}</td><td className="n">{pesos(p.ventas)}</td><td className="n">{pesos(p.comision)}</td><td className="n">{pesos(p.a_pagar)}</td></tr>
                ))}</tbody>
                <tfoot><tr><td>Total</td><td /><td className="n">{pesos(d.totales.ventas)}</td><td className="n">{pesos(d.totales.comision)}</td><td className="n">{pesos(d.totales.aPagar)}</td></tr></tfoot>
              </table>
            )}
          </div>
        </>
      )}
    </Marco>
  );
}
