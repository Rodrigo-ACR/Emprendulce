import { useEffect, useState } from 'react';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { tableroPedidos, cambiarEstadoPedido, verAjustesPedidos, cambiarTiempoAceptar } from '../../services/pedidos.js';
import { pesos } from '../../utils/formato.js';

// Columnas del tablero y qué estados van en cada una
const COLUMNAS = [
  ['Nuevos', ['pagado']],
  ['En preparación', ['aceptado', 'preparando']],
  ['Listos', ['listo', 'en_camino']],
  ['Terminados', ['entregado', 'cancelado']],
];

// El siguiente paso según el estado (y el tipo de entrega)
function siguiente(p) {
  if (p.estado === 'pagado') return ['aceptado', 'Aceptar pedido'];
  if (p.estado === 'aceptado') return ['preparando', 'Empezar a preparar'];
  if (p.estado === 'preparando') return ['listo', 'Marcar como listo'];
  if (p.estado === 'listo') return p.tipo_entrega === 'despacho' ? ['en_camino', 'Salió a despacho'] : ['entregado', 'Entregado'];
  if (p.estado === 'en_camino') return ['entregado', 'Entregado'];
  return null;
}

const Tablero = styled.div`
  display: grid;
  grid-template-columns: repeat(4, minmax(240px, 1fr));
  gap: var(--esp-3);
  overflow-x: auto;
  align-items: start;
  .col { background: var(--color-fondo); border-radius: var(--radio-l); padding: var(--esp-3); display: grid; gap: var(--esp-3); }
  .col h2 { font-family: var(--fuente-botones); font-size: var(--tam-m); display: flex; justify-content: space-between; }
  .tarjeta { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-3); display: grid; gap: 6px; font-size: var(--tam-s); }
  .tarjeta.urgente { border: 2px solid var(--color-primario); }
  .alergia { background: var(--color-aviso-fondo); border-radius: var(--radio-s); padding: 4px 8px; display: flex; gap: 6px; align-items: center; font-weight: 600; }
  .gana { color: #2F7D5D; font-weight: 600; }
  @media (max-width: 860px) { grid-template-columns: repeat(4, 260px); }
`;

// Nombre de cada tiempo para el selector
const TIEMPOS = { 15: '15 minutos', 30: '30 minutos', 60: '1 hora', 120: '2 horas', 240: '4 horas' };

const Ajuste = styled.label`
  display: flex;
  align-items: center;
  gap: var(--esp-2);
  flex-wrap: wrap;
  font-size: var(--tam-s);
  font-weight: 600;
  select { height: 40px; border-radius: var(--radio-m); border: 1.5px solid var(--color-borde); padding: 0 var(--esp-2); background: var(--color-blanco); }
  small { flex-basis: 100%; font-weight: 400; color: var(--color-texto-suave); }
`;

// Horas, minutos y segundos que quedan para aceptar (0:00 si ya venció)
// (con tiempos de 1 hora o más se muestran también las horas, por ejemplo 1:45:09)
function quedan(hasta, ahora) {
  const s = Math.max(0, Math.floor((new Date(hasta) - ahora) / 1000));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const seg = String(s % 60).padStart(2, '0');
  return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${seg}` : `${m}:${seg}`;
}

export default function PanelPedidos() {
  const lista = useDatos(() => tableroPedidos(), []);
  const [ahora, setAhora] = useState(Date.now());
  const [rechazar, setRechazar] = useState(null);
  const [aviso, setAviso] = useState('');
  const [ocupado, setOcupado] = useState(null); // código del pedido que se está moviendo
  const ajustes = useDatos(() => verAjustesPedidos(), []);

  // Esta parte guarda el tiempo para aceptar que eligió la pastelería
  const cambiarTiempo = async (minutos) => {
    try {
      await cambiarTiempoAceptar(minutos);
      setAviso(`Listo: los pedidos nuevos tendrán ${TIEMPOS[minutos]} para aceptarse.`);
      ajustes.recargar();
    } catch (e) { setAviso(e.message); }
  };

  // Reloj para la cuenta regresiva y recarga del tablero cada 20 segundos
  useEffect(() => {
    const reloj = setInterval(() => setAhora(Date.now()), 1000);
    const recarga = setInterval(lista.recargar, 20000);
    return () => { clearInterval(reloj); clearInterval(recarga); };
  }, [lista.recargar]);

  // Mueve el pedido al estado indicado y recarga
  // (mientras se guarda, los botones de ese pedido quedan desactivados para no apretar dos veces)
  const mover = async (p, estado) => {
    setOcupado(p.codigo);
    try { await cambiarEstadoPedido(p.codigo, estado); setAviso(`Pedido ${p.codigo} actualizado.`); await lista.recargar(); }
    catch (e) { setAviso(e.message); }
    finally { setOcupado(null); }
  };

  if (lista.cargando && !lista.datos) return <Cargando texto="Cargando pedidos..." />;
  if (lista.error) return <Estado texto={lista.error.message} alReintentar={lista.recargar} />;

  return (
    <>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'start', gap: 16, flexWrap: 'wrap', marginBottom: 16 }}>
        <h1 style={{ fontSize: 30 }}>Pedidos</h1>
        {/* Selector del tiempo para aceptar pedidos */}
        {ajustes.datos && (
          <Ajuste>Tiempo para aceptar
            <select value={ajustes.datos.minutosAceptar} onChange={(e) => cambiarTiempo(Number(e.target.value))}>
              {ajustes.datos.permitidos.map((m) => <option key={m} value={m}>{TIEMPOS[m]}</option>)}
            </select>
            <small>Si no aceptas a tiempo, el pedido se cancela y se le devuelve la plata a la clienta.</small>
          </Ajuste>
        )}
      </div>
      {aviso && <p role="status" style={{ marginTop: 0 }}>{aviso}</p>}
      <Tablero>
        {COLUMNAS.map(([titulo, estados]) => {
          const deCol = lista.datos.filter((p) => estados.includes(p.estado));
          return (
            <section className="col" key={titulo} aria-label={titulo}>
              <h2>{titulo}<span>{deCol.length}</span></h2>
              {deCol.length === 0 && <small style={{ color: 'var(--color-texto-suave)' }}>Nada por aquí</small>}
              {deCol.map((p) => {
                const paso = siguiente(p);
                return (
                  <article className={`tarjeta${p.estado === 'pagado' ? ' urgente' : ''}`} key={p.codigo}>
                    <b>{p.codigo}, {p.clienta}</b>
                    <span>{p.tipo_entrega === 'despacho' ? 'Despacho' : 'Retiro'} el {new Date(p.entrega_programada).toLocaleString('es-CL', { weekday: 'short', day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit', hour12: false })}</span>
                    {p.items.map((it, i) => <span key={i}>{it.cantidad} x {it.nombre}{it.texto && `. Escribir: "${it.texto}"`}</span>)}
                    {p.alergia_avisada && <span className="alergia"><Icono nombre="alerta" tam={16} />Alergia: {p.alergia_avisada}</span>}
                    {p.nota && <span>Nota: {p.nota}</span>}
                    {p.ganancia > 0 && <span className="gana">Tu ganancia: {pesos(p.ganancia)}</span>}
                    {p.estado === 'pagado' && <span>Acepta antes de <b>{quedan(p.aceptar_antes, ahora)}</b> o se cancela solo.</span>}
                    {p.estado === 'cancelado' && <span><b>Cancelado</b></span>}
                    {p.estado === 'entregado' && <span><b>Entregado</b></span>}
                    {paso && <Boton onClick={() => mover(p, paso[0])} disabled={ocupado === p.codigo}>{ocupado === p.codigo ? 'Guardando...' : paso[1]}</Boton>}
                    {p.estado === 'pagado' && <Boton variante="texto" onClick={() => setRechazar(p)} disabled={ocupado === p.codigo}>Rechazar</Boton>}
                  </article>
                );
              })}
            </section>
          );
        })}
      </Tablero>

      <Modal abierto={!!rechazar} alCerrar={() => setRechazar(null)} titulo="Rechazar pedido">
        {rechazar && (
          <div style={{ textAlign: 'center', display: 'grid', gap: 12 }}>
            <h2 style={{ fontSize: 22 }}>¿Rechazar {rechazar.codigo}?</h2>
            <p style={{ margin: 0, color: 'var(--color-texto-suave)' }}>Le devolvemos la plata a {rechazar.clienta} y el pedido queda cancelado.</p>
            <Boton variante="peligro" ancho onClick={() => { mover(rechazar, 'cancelado'); setRechazar(null); }}>Sí, rechazar</Boton>
            <Boton variante="texto" onClick={() => setRechazar(null)}>Cancelar</Boton>
          </div>
        )}
      </Modal>
    </>
  );
}
