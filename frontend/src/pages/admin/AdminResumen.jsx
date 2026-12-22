import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import GraficoBarras from '../../components/GraficoBarras/GraficoBarras.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { useSesion } from '../../hooks/useSesion.jsx';
import { resumenAdmin } from '../../services/reportes.js';
import { pesos } from '../../utils/formato.js';

const Marco = styled.div`
  display: grid;
  gap: var(--esp-4);
  h1 { font-size: 30px; }
  .sub { color: var(--color-texto-suave); margin: 0; }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); }
  .caja h2 { font-family: var(--fuente-botones); font-size: var(--tam-m); margin-bottom: var(--esp-3); }
  .dos { display: grid; grid-template-columns: minmax(0, 1.4fr) minmax(0, 1fr); gap: var(--esp-4); }
  table { width: 100%; border-collapse: collapse; font-size: var(--tam-s); }
  th { text-align: left; color: var(--color-texto-suave); font-weight: 600; padding-bottom: 6px; }
  td { padding: 6px 0; border-top: 1px solid var(--color-borde); }
  @media (max-width: 900px) { .dos { grid-template-columns: minmax(0, 1fr); } }
`;
const Tarjetas = styled.div`
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--esp-3);
  div { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: 4px; }
  small { color: var(--color-texto-suave); }
  b { font-family: var(--fuente-botones); font-size: 26px; }
  span { font-size: var(--tam-xs); color: var(--color-texto-suave); }
  @media (max-width: 900px) { grid-template-columns: repeat(2, minmax(0, 1fr)); }
`;
const Miga = styled.div`
  background: #fff8fa;
  border: 2px solid var(--color-primario);
  border-radius: var(--radio-l);
  padding: var(--esp-4);
  display: grid;
  gap: var(--esp-3);
  h2 { font-family: var(--fuente-botones); font-size: var(--tam-m); display: flex; gap: var(--esp-2); align-items: center; }
  p { margin: 0; font-size: var(--tam-m); line-height: 1.6; }
  .botones { display: flex; gap: var(--esp-2); flex-wrap: wrap; }
`;

// "+12 % vs el mes pasado" (o nada si no hay con qué comparar)
function variacion(v) {
  if (v === null || v === undefined) return 'Sin datos del mes pasado';
  return `${v > 0 ? '+' : ''}${v} % vs el mes pasado`;
}

export default function AdminResumen() {
  const { usuario } = useSesion();
  const { datos: d, error, cargando, recargar } = useDatos(() => resumenAdmin(), []);
  if (cargando && !d) return <Cargando texto="Sumando las cifras..." />;
  if (error) return <Estado texto={error.message} alReintentar={recargar} />;

  return (
    <Marco>
      <div>
        <h1>Hola, {usuario?.nombre?.split(' ')[0] || 'admin'}</h1>
        <p className="sub">Así va Emprendulce este mes.</p>
      </div>

      <Tarjetas>
        <div><small>Ventas del mes</small><b>{pesos(d.ventasMes)}</b><span>{variacion(d.variacionVentas)}</span></div>
        <div><small>Comisión ganada</small><b>{pesos(d.comisionMes)}</b><span>{d.pedidosMes} pedido(s) pagados</span></div>
        <div><small>Pastelerías activas</small><b>{d.pasteleriasActivas}</b><span>{d.pasteleriasNuevas} nueva(s) este mes</span></div>
        <div><small>Postulaciones pendientes</small><b>{d.postulacionesPendientes}</b><span>{d.postulacionesPendientes ? 'Revisar hoy' : 'Todo al día'}</span></div>
      </Tarjetas>

      <div className="dos">
        <div className="caja">
          <GraficoBarras titulo="Ventas por semana" datos={d.ventasPorSemana.map((s) => ({ etiqueta: s.semana, valor: Number(s.ventas) }))} formato={pesos} />
        </div>
        <Miga>
          <h2><Icono carpeta="svg-logos" nombre="miga" tam={34} />Resumen de Miga</h2>
          <p>{d.resumenMiga}</p>
          <div className="botones">
            {d.postulacionesPendientes > 0 && <Boton as={Link} to="/admin/postulaciones">Revisar postulaciones</Boton>}
            {d.resenasReportadas > 0 && <Boton as={Link} to="/admin/resenas" variante="contorno">Ver reseñas reportadas</Boton>}
          </div>
        </Miga>
      </div>

      <div className="dos">
        <div className="caja">
          <h2>Pastelerías con más reclamos (30 días)</h2>
          {d.reclamos.length === 0 ? <p className="sub">Ninguna pastelería tiene reclamos. Bien.</p> : (
            <table>
              <thead><tr><th>Pastelería</th><th>Reclamos</th><th>Motivo principal</th></tr></thead>
              <tbody>{d.reclamos.map((r) => (
                <tr key={r.slug}><td><Link to={`/p/${r.slug}`} style={{ fontWeight: 600 }}>{r.nombre}</Link></td><td>{r.reclamos}</td><td>{r.motivo}</td></tr>
              ))}</tbody>
            </table>
          )}
        </div>
        <div className="caja" style={{ display: 'grid', gap: 8, alignContent: 'start' }}>
          <h2>Merma Cero</h2>
          <b style={{ fontFamily: 'var(--fuente-botones)', fontSize: 34 }}>{String(d.kgSalvados).replace('.', ',')} kg</b>
          <span className="sub">de comida salvada este mes con los packs sorpresa.{d.variacionKg !== null && ` ${variacion(d.variacionKg)}.`}</span>
        </div>
      </div>
    </Marco>
  );
}
