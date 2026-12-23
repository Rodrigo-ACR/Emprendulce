import { Link, useOutletContext } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../../components/Icono/Icono.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import { fechaCorta } from '../../utils/disponibilidad.js';

/*
 * Resumen del panel de la pastelería (la primera página al entrar).
 * - Avisos: lo que conviene revisar (pedidos por aceptar, reseñas, fotos, perfil, tienda pausada...).
 * - Ahora: por aceptar, en preparación, listos y para entregar hoy.
 * - Pedidos de los últimos 7 días (barras), lo más pedido y las próximas entregas.
 * Solo cantidades: la plata y las ganancias viven en la app.
 * Los datos llegan del menú del panel (LayoutPanel), que los actualiza cada minuto.
 */
const Marco = styled.div`
  display: grid;
  gap: var(--esp-5);
  max-width: 1040px;
  h1 { font-size: var(--tam-xl); margin: 0; }
  h2 { font-family: var(--fuente-botones); font-size: var(--tam-l); margin: 0 0 var(--esp-3); }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); min-width: 0; }
  .avisos { display: grid; gap: var(--esp-2); }
  .aviso { display: flex; align-items: center; gap: var(--esp-3); padding: var(--esp-3); border-radius: var(--radio-m); border: 1px solid var(--color-borde); background: var(--color-blanco); color: var(--color-texto); text-decoration: none; font-size: var(--tam-s); }
  .aviso.fuerte { background: #FFF4D6; border-color: #E8C15A; }
  .aviso b { font-family: var(--fuente-botones); }
  .aviso .ir { margin-left: auto; color: var(--color-primario); font-weight: 600; white-space: nowrap; }
  .aviso:hover { border-color: var(--color-primario); }
  .todo-bien { display: flex; align-items: center; gap: var(--esp-2); color: #2F7D5D; font-weight: 600; margin: 0; }
  .numeros { display: grid; grid-template-columns: repeat(4, 1fr); gap: var(--esp-3); }
  .numero { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-3) var(--esp-4); text-decoration: none; color: var(--color-texto); }
  .numero b { display: block; font-family: var(--fuente-titulos); font-size: 34px; line-height: 1.1; }
  .numero span { font-size: var(--tam-s); color: var(--color-texto-suave); }
  .numero.alerta b { color: var(--color-primario); }
  .dos { display: grid; grid-template-columns: 1.3fr 1fr; gap: var(--esp-4); align-items: start; }
  .lista { list-style: none; margin: 0; padding: 0; display: grid; }
  .lista li { display: flex; justify-content: space-between; gap: var(--esp-3); padding: 8px 0; border-top: 1px solid var(--color-borde); font-size: var(--tam-s); }
  .lista li:first-child { border-top: none; }
  .vacio { color: var(--color-texto-suave); font-size: var(--tam-s); margin: 0; }
  .solo-lector { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
  @media (max-width: 860px) { .numeros { grid-template-columns: 1fr 1fr; } .dos { grid-template-columns: 1fr; } }
`;
// Barras de pedidos por día: una sola serie, barras finas con la punta redondeada
const Barras = styled.div`
  display: grid;
  grid-template-columns: repeat(7, 1fr);
  gap: var(--esp-2);
  align-items: end;
  height: 170px;
  .col { display: grid; grid-template-rows: auto 1fr auto; justify-items: center; height: 100%; gap: 4px; min-width: 0; }
  .valor { font-size: var(--tam-xs); font-weight: 600; color: var(--color-texto); }
  .pista { width: 100%; display: flex; align-items: flex-end; justify-content: center; border-bottom: 1px solid var(--color-borde); }
  .barra { width: min(28px, 70%); background: var(--color-primario); border-radius: 4px 4px 0 0; min-height: 2px; }
  .barra.hoy { background: var(--color-texto); }
  .dia { font-size: var(--tam-xs); color: var(--color-texto-suave); text-transform: capitalize; }
`;

const ESTADOS = { pagado: 'Por aceptar', aceptado: 'Aceptado', preparando: 'Preparando', listo: 'Listo', en_camino: 'En camino' };
const DIAS = ['dom', 'lun', 'mar', 'mié', 'jue', 'vie', 'sáb'];

// Día de la semana de una fecha AAAA-MM-DD (sin zona: es una fecha de Chile)
const diaSemana = (iso) => DIAS[new Date(`${iso}T12:00:00`).getDay()];
// Fecha y hora de entrega en Chile, corta: "mar 24, 14:00"
const cuando = (iso) => new Intl.DateTimeFormat('es-CL', { timeZone: 'America/Santiago', weekday: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).format(new Date(iso));

/** Arma la lista de avisos a partir de lo que mandan Pedidos y Catálogo (los urgentes primero). */
function armarAvisos(resumen, avisos) {
  const lista = [];
  const porAceptar = Number(resumen?.ahora?.por_aceptar) || 0;
  if (porAceptar) lista.push({ fuerte: true, icono: 'reloj', texto: <><b>{porAceptar === 1 ? '1 pedido' : `${porAceptar} pedidos`} por aceptar.</b> Si no lo aceptas a tiempo, se cancela y se devuelve la plata.</>, ir: 'pedidos', accion: 'Ver pedidos' });
  if (avisos?.pausada) lista.push({ fuerte: true, icono: 'alerta', texto: <><b>Tu tienda está pausada.</b> Nadie puede pedir hasta que la vuelvas a abrir.</>, ir: 'tienda', accion: 'Abrir tienda' });
  const sinResp = Number(avisos?.resenas_sin_responder) || 0;
  if (sinResp) lista.push({ icono: 'favorito', texto: <><b>{sinResp === 1 ? '1 reseña' : `${sinResp} reseñas`} sin responder.</b> Responder ayuda a que te elijan.</>, ir: 'resenas', accion: 'Responder' });
  const sinFoto = Number(avisos?.productos_sin_foto) || 0;
  if (sinFoto) lista.push({ icono: 'foto', texto: <><b>{sinFoto === 1 ? '1 producto' : `${sinFoto} productos`} sin foto.</b> Con foto se venden mucho más.</>, ir: 'productos', accion: 'Ver productos' });
  if (avisos?.proximo_cerrado) {
    const c = avisos.proximo_cerrado;
    lista.push({ icono: 'calendario', texto: <><b>Días cerrados:</b> {c.desde === c.hasta ? `el ${fechaCorta(c.desde)}` : `del ${fechaCorta(c.desde)} al ${fechaCorta(c.hasta)}`}{c.motivo ? ` (${c.motivo})` : ''}.</>, ir: 'tienda', accion: 'Cambiar' });
  }
  if (avisos?.perfil_falta?.length) lista.push({ icono: 'editar', texto: <><b>A tu perfil le falta:</b> {avisos.perfil_falta.join(', ')}.</>, ir: 'tienda', accion: 'Completar' });
  return lista;
}

export default function PanelResumen() {
  const panel = useOutletContext() || {};
  const { resumen, avisos } = panel;
  if (!resumen && !avisos) return <Cargando texto="Armando tu resumen..." />;

  const ahora = resumen?.ahora || {};
  const dias = resumen?.dias || [];
  const max = Math.max(1, ...dias.map((d) => Number(d.pedidos) || 0));
  const totalSemana = dias.reduce((s, d) => s + (Number(d.pedidos) || 0), 0);
  const maxTop = Math.max(1, ...(resumen?.masPedidos || []).map((x) => x.unidades));
  const lista = armarAvisos(resumen, avisos);

  return (
    <Marco>
      <h1>Hola{avisos?.nombre ? `, ${avisos.nombre}` : ''}</h1>

      {/* Avisos */}
      <section className="caja" aria-labelledby="t-avisos">
        <h2 id="t-avisos">Para revisar</h2>
        {lista.length === 0 ? (
          <p className="todo-bien"><Icono nombre="check" tam={20} />Todo al día. ¡Bien!</p>
        ) : (
          <div className="avisos">
            {lista.map((a, i) => (
              <Link key={i} to={`/panel/${a.ir}`} className={`aviso${a.fuerte ? ' fuerte' : ''}`}>
                <Icono nombre={a.icono} tam={22} /><span>{a.texto}</span><span className="ir">{a.accion}</span>
              </Link>
            ))}
          </div>
        )}
      </section>

      {/* Ahora */}
      <section aria-label="Pedidos ahora" className="numeros">
        <Link to="/panel/pedidos" className={`numero${Number(ahora.por_aceptar) ? ' alerta' : ''}`}><b>{ahora.por_aceptar ?? 0}</b><span>Por aceptar</span></Link>
        <Link to="/panel/pedidos" className="numero"><b>{ahora.preparando ?? 0}</b><span>En preparación</span></Link>
        <Link to="/panel/pedidos" className="numero"><b>{ahora.listos ?? 0}</b><span>Listos</span></Link>
        <Link to="/panel/pedidos" className="numero"><b>{ahora.para_hoy ?? 0}</b><span>Para entregar hoy</span></Link>
      </section>

      <div className="dos">
        {/* Pedidos por día */}
        <section className="caja" aria-labelledby="t-semana">
          <h2 id="t-semana">Pedidos de los últimos 7 días <span className="vacio" style={{ fontFamily: 'inherit' }}>({totalSemana})</span></h2>
          <Barras aria-hidden="true">
            {dias.map((d, i) => (
              <div className="col" key={d.dia} title={`${diaSemana(d.dia)} ${fechaCorta(d.dia)}: ${d.pedidos} ${Number(d.pedidos) === 1 ? 'pedido' : 'pedidos'}`}>
                <span className="valor">{Number(d.pedidos) > 0 ? d.pedidos : ''}</span>
                <div className="pista" style={{ height: '100%' }}>
                  <div className={`barra${i === dias.length - 1 ? ' hoy' : ''}`} style={{ height: `${(Number(d.pedidos) / max) * 100}%` }} />
                </div>
                <span className="dia">{i === dias.length - 1 ? 'hoy' : diaSemana(d.dia)}</span>
              </div>
            ))}
          </Barras>
          {/* La misma información en tabla, para lectores de pantalla */}
          <table className="solo-lector">
            <caption>Pedidos por día</caption>
            <tbody>{dias.map((d) => <tr key={d.dia}><th scope="row">{fechaCorta(d.dia)}</th><td>{d.pedidos}</td></tr>)}</tbody>
          </table>
        </section>

        {/* Lo más pedido */}
        <section className="caja" aria-labelledby="t-top">
          <h2 id="t-top">Lo más pedido (30 días)</h2>
          {resumen?.masPedidos?.length ? (
            <ul className="lista">
              {resumen.masPedidos.map((x) => (
                <li key={x.nombre} style={{ display: 'grid', gridTemplateColumns: '1fr', gap: 4 }}>
                  <span style={{ display: 'flex', justifyContent: 'space-between', gap: 8 }}><span>{x.nombre}</span><b>{x.unidades}</b></span>
                  <span aria-hidden="true" style={{ height: 6, borderRadius: 4, background: 'var(--color-fondo)' }}>
                    <span style={{ display: 'block', height: '100%', width: `${(x.unidades / maxTop) * 100}%`, background: 'var(--color-primario)', borderRadius: 4 }} />
                  </span>
                </li>
              ))}
            </ul>
          ) : <p className="vacio">Todavía no hay pedidos este mes.</p>}
        </section>
      </div>

      {/* Próximas entregas */}
      <section className="caja" aria-labelledby="t-proximas">
        <h2 id="t-proximas">Próximas entregas</h2>
        {resumen?.proximas?.length ? (
          <ul className="lista">
            {resumen.proximas.map((x) => (
              <li key={x.codigo}>
                <span><b>{x.codigo}</b>, {x.clienta}, {x.tipo_entrega === 'despacho' ? 'despacho' : 'retiro'}</span>
                <span style={{ textAlign: 'right' }}>{cuando(x.entrega_programada)}<br /><small style={{ color: 'var(--color-texto-suave)' }}>{ESTADOS[x.estado] || x.estado}</small></span>
              </li>
            ))}
          </ul>
        ) : <p className="vacio">No tienes entregas pendientes.</p>}
      </section>
    </Marco>
  );
}
