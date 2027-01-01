import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { useCarrito } from '../../hooks/useCarrito.jsx';
import { detallePedido, iniciarPago, irAPagar } from '../../services/pedidos.js';
import { pesos } from '../../utils/formato.js';
import OpinarPedido from '../../components/OpinarPedido/OpinarPedido.jsx';
import { formatearChile } from '../../utils/fechas.js';

const Marco = styled.div`
  max-width: 820px;
  margin: 0 auto;
  display: grid;
  gap: var(--esp-4);
  h1 { font-size: var(--tam-xl); }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); }
  .banner { border-radius: var(--radio-l); padding: var(--esp-3) var(--esp-4); font-weight: 600; display: flex; gap: var(--esp-3); align-items: center; flex-wrap: wrap; justify-content: space-between; }
  .ok { background: var(--color-exito-fondo); color: #2F7D5D; }
  .mal { background: var(--color-error-fondo); color: var(--color-error); }
  .fila { display: flex; justify-content: space-between; padding: 6px 0; border-top: 1px solid var(--color-borde); font-size: var(--tam-s); }
`;
const Pasos = styled.ol`
  display: flex;
  list-style: none;
  padding: 0;
  margin: 0;
  li { flex: 1; text-align: center; font-size: var(--tam-xs); position: relative; color: var(--color-texto-suave); }
  li::before { content: ''; display: block; width: 28px; height: 28px; border-radius: 50%; margin: 0 auto 6px; background: var(--color-blanco); border: 3px solid var(--color-borde); position: relative; z-index: 1; }
  li:not(:first-child)::after { content: ''; position: absolute; top: 13px; right: 50%; width: 100%; height: 3px; background: var(--color-borde); }
  li.hecho { color: var(--color-texto); font-weight: 600; }
  li.hecho::before { background: var(--color-secundario); border-color: var(--color-secundario); }
  li.hecho::after { background: var(--color-secundario); }
`;

const NOMBRES = { pagado: 'Pagado', aceptado: 'Aceptado', preparando: 'Preparando', listo: 'Listo', en_camino: 'En camino', entregado: 'Entregado' };

export default function Seguimiento() {
  const { codigo } = useParams();
  const [params] = useSearchParams();
  const ir = useNavigate();
  const { vaciar } = useCarrito();
  const pago = params.get('pago');
  const { datos: p, error, cargando, recargar } = useDatos(() => detallePedido(codigo), [codigo]);
  const [reintentando, setReintentando] = useState(false);

  // Si el pago salió aprobado, el carrito ya se puede vaciar
  useEffect(() => { if (pago === 'aprobado') vaciar(); }, [pago, vaciar]);

  // Mientras el pedido avanza, se actualiza solo cada 20 segundos
  // Si el pago está "por confirmar" (el banco no respondió a tiempo) se sigue revisando hasta que se resuelva
  const porConfirmar = p?.pago === 'por_confirmar';
  const final = p && !porConfirmar && p.pago !== 'reembolso_pendiente' && ['entregado', 'cancelado', 'pendiente_pago'].includes(p.estado);
  useEffect(() => {
    if (!p || final) return;
    const t = setInterval(recargar, 20000);
    return () => clearInterval(t);
  }, [p, final, recargar]);

  // Vuelve a intentar el pago de un pedido que quedó pendiente
  const reintentar = async () => {
    setReintentando(true);
    try { irAPagar(await iniciarPago(codigo), ir); } catch { setReintentando(false); }
  };

  if (cargando && !p) return <Cargando />;
  if (error) return <Estado texto="No encontramos ese pedido." />;

  const pasos = ['pagado', 'aceptado', 'preparando', 'listo', ...(p.tipo_entrega === 'despacho' ? ['en_camino'] : []), 'entregado'];
  const hechos = new Set(p.historial.map((h) => h.estado));
  const entrega = formatearChile(p.entrega_programada, { weekday: 'long', day: 'numeric', month: 'long', hour: '2-digit', minute: '2-digit' });

  return (
    <Marco>
      {pago === 'aprobado' && <div className="banner ok" role="status"><span>¡Pago aprobado! {p.pasteleria} ya recibió tu pedido.</span></div>}
      {/* El banco no confirmó a tiempo: no se ofrece pagar de nuevo para no cobrar dos veces */}
      {porConfirmar && (
        <div className="banner ok" role="status">
          <span>Estamos confirmando tu pago con el banco. Esto puede tardar unos minutos; no pagues de nuevo. Esta página se actualiza sola.</span>
        </div>
      )}
      {p.estado === 'pendiente_pago' && !porConfirmar && (
        <div className="banner mal" role="alert">
          <span>{pago === 'anulado' ? 'Anulaste el pago.' : 'El pago no se completó.'} Tu pedido está guardado.</span>
          <Boton onClick={reintentar} disabled={reintentando}>Reintentar pago</Boton>
        </div>
      )}
      {p.estado === 'cancelado' && (
        <div className="banner mal" role="status">
          <span>
            {p.motivo_rechazo ? `${p.pasteleria} no pudo tomar tu pedido. Motivo: ${p.motivo_rechazo}.` : 'Este pedido fue cancelado.'}
            {p.pago === 'reembolsado' && ' Te devolvimos la plata.'}{p.pago === 'reembolso_pendiente' && ' Estamos devolviendo tu plata; te avisaremos por correo.'}
          </span>
        </div>
      )}

      <h1>Pedido {p.codigo}</h1>
      {p.estado !== 'pendiente_pago' && p.estado !== 'cancelado' && (
        <div className="caja">
          <Pasos aria-label="Estado del pedido">
            {pasos.map((s) => <li key={s} className={hechos.has(s) ? 'hecho' : ''} aria-current={p.estado === s ? 'step' : undefined}>{NOMBRES[s]}</li>)}
          </Pasos>
        </div>
      )}
      <div className="caja">
        <p style={{ marginTop: 0, display: 'flex', alignItems: 'center', gap: 8 }}><Icono nombre="tienda" tam={22} /><Link to={`/p/${p.slug}`} style={{ fontWeight: 600 }}>{p.pasteleria}</Link></p>
        <p>{p.tipo_entrega === 'despacho' ? `Despacho a ${p.direccion}` : `Retiro en ${p.pasteleria_direccion}`}, el {entrega}.</p>
        {p.items.map((it, i) => (
          <div className="fila" key={i}><span>{it.cantidad} x {it.nombre}{it.texto && ` (escribir "${it.texto}")`}</span><span>{pesos(it.cantidad * it.precio_unitario)}</span></div>
        ))}
        <div className="fila"><span>Despacho</span><span>{pesos(p.despacho)}</span></div>
        <div className="fila" style={{ fontWeight: 700, fontSize: 18 }}><span>Total</span><span>{pesos(p.total)}</span></div>
        {p.boleta && <p style={{ marginBottom: 0, fontSize: 14 }}>Boleta electrónica N° {String(p.boleta).padStart(7, '0')}</p>}
      </div>
      {/* Entregado: la clienta opina (o ve su opinión y la respuesta de la pastelería) */}
      <OpinarPedido codigo={p.codigo} pasteleria={p.pasteleria} puedeOpinar={p.puede_opinar} resena={p.resena}
                    productos={p.productos || []} alOpinar={recargar} />
    </Marco>
  );
}
