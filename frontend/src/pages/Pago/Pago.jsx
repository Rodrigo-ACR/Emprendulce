import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useCarrito } from '../../hooks/useCarrito.jsx';
import { crearPedido, iniciarPago, irAPagar, misDirecciones } from '../../services/pedidos.js';
import { pesos } from '../../utils/formato.js';
import { chileAIso, diaChile } from '../../utils/fechas.js';

const Marco = styled.form`
  display: grid;
  grid-template-columns: 1fr 340px;
  gap: var(--esp-5);
  align-items: start;
  h1 { font-size: var(--tam-xl); }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-3); }
  .caja h2 { font-family: var(--fuente-botones); font-size: var(--tam-l); }
  label { display: grid; gap: 4px; font-size: var(--tam-s); font-weight: 600; }
  input, select, textarea { border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2) var(--esp-3); background: var(--color-fondo); font-weight: 400; }
  input, select { height: 44px; }
  .opciones { display: flex; gap: var(--esp-3); flex-wrap: wrap; }
  .opcion { flex: 1; min-width: 180px; border: 2px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-3); cursor: pointer; display: flex; gap: var(--esp-2); }
  .opcion:has(input:checked) { border-color: var(--color-primario); background: #fff5f7; }
  .opcion input { height: auto; accent-color: var(--color-primario); }
  .dos { display: grid; grid-template-columns: 1fr 1fr; gap: var(--esp-3); }
  .resumen .fila { display: flex; justify-content: space-between; font-size: var(--tam-s); }
  @media (max-width: 860px) { grid-template-columns: 1fr; }
`;

// Horas que se pueden elegir para retiro o despacho
const HORAS = ['10:00', '11:00', '12:00', '13:00', '14:00', '15:00', '16:00', '17:00', '18:00', '19:00'];

// Fecha de hoy en Chile más los días pedidos, en formato AAAA-MM-DD (no depende de la zona del computador)
const dia = (sumar) => diaChile(sumar);

export default function Pago() {
  const { pasteleria, items, subtotal, anticipo } = useCarrito();
  const ir = useNavigate();
  const [tipo, setTipo] = useState('retiro');
  const [direcciones, setDirecciones] = useState([]);
  const [direccionId, setDireccionId] = useState('');   // '' = escribir una nueva
  const [nueva, setNueva] = useState({ calle: '', numero: '', depto: '', comuna: '', referencia: '' });
  const [fecha, setFecha] = useState(dia(Math.max(1, anticipo)));
  const [hora, setHora] = useState('12:00');
  const [nota, setNota] = useState('');
  const [alergia, setAlergia] = useState('');
  const [error, setError] = useState('');
  const [enviando, setEnviando] = useState(false);

  // Trae las direcciones guardadas para no escribirlas de nuevo
  useEffect(() => {
    misDirecciones().then((d) => { setDirecciones(d); if (d.length) setDireccionId(d[0].id); }).catch(() => {});
  }, []);

  const minimo = useMemo(() => dia(anticipo), [anticipo]);
  if (!items.length) return <Estado icono="cupcake" texto="Tu carrito está vacío. Agrega algo antes de pagar." />;

  /**
   * Al pagar:
   * 1. Crea el pedido (el servidor revisa productos, fecha y calcula el total con SUS precios).
   * 2. Inicia el pago en Webpay y lleva a la clienta al formulario de pago.
   */
  const pagar = async (e) => {
    e.preventDefault();
    setError('');
    if (tipo === 'despacho' && !direccionId && (!nueva.calle.trim() || !nueva.numero.trim() || !nueva.comuna.trim())) {
      setError('Completa calle, número y comuna para el despacho.');
      return;
    }
    setEnviando(true);
    try {
      const pedido = await crearPedido({
        items: items.map((x) => ({ tamanoId: x.tamanoId, cantidad: x.cantidad, textoTorta: x.textoTorta || null })),
        tipoEntrega: tipo,
        direccionId: tipo === 'despacho' && direccionId ? direccionId : null,
        direccionNueva: tipo === 'despacho' && !direccionId ? nueva : null,
        // La fecha y hora elegidas son de Chile: se pasan a UTC sin usar la zona del computador
        entrega: chileAIso(fecha, hora),
        nota: nota.trim() || null,
        alergia: alergia.trim() || null,
      });
      const pago = await iniciarPago(pedido.codigo);
      irAPagar(pago, ir);
    } catch (err) {
      setError(err.message);
      setEnviando(false);
    }
  };

  return (
    <Marco onSubmit={pagar} noValidate>
      <div style={{ display: 'grid', gap: 'var(--esp-4)' }}>
        <h1>Pago</h1>
        <div className="caja">
          <h2>¿Cómo lo recibes?</h2>
          <div className="opciones" role="radiogroup">
            <label className="opcion"><input type="radio" name="tipo" checked={tipo === 'retiro'} onChange={() => setTipo('retiro')} />Retiro en {pasteleria.nombre}</label>
            <label className="opcion"><input type="radio" name="tipo" checked={tipo === 'despacho'} onChange={() => setTipo('despacho')} />Despacho a domicilio</label>
          </div>
          {tipo === 'despacho' && (
            <>
              {direcciones.length > 0 && (
                <label>Dirección
                  <select value={direccionId} onChange={(e) => setDireccionId(e.target.value)}>
                    {direcciones.map((d) => <option key={d.id} value={d.id}>{d.calle} {d.numero}{d.depto ? `, ${d.depto}` : ''}, {d.comuna}</option>)}
                    <option value="">Otra dirección</option>
                  </select>
                </label>
              )}
              {!direccionId && (
                <>
                  <div className="dos">
                    <label>Calle<input value={nueva.calle} onChange={(e) => setNueva({ ...nueva, calle: e.target.value })} maxLength={100} autoComplete="address-line1" /></label>
                    <label>Número<input value={nueva.numero} onChange={(e) => setNueva({ ...nueva, numero: e.target.value })} maxLength={10} /></label>
                    <label>Depto (opcional)<input value={nueva.depto} onChange={(e) => setNueva({ ...nueva, depto: e.target.value })} maxLength={20} /></label>
                    <label>Comuna<input value={nueva.comuna} onChange={(e) => setNueva({ ...nueva, comuna: e.target.value })} maxLength={50} /></label>
                  </div>
                  <label>Referencia (opcional)<input value={nueva.referencia} onChange={(e) => setNueva({ ...nueva, referencia: e.target.value })} maxLength={160} placeholder="Casa con reja verde" /></label>
                </>
              )}
            </>
          )}
          <div className="dos">
            <label>Día<input type="date" value={fecha} min={minimo} max={dia(30)} onChange={(e) => setFecha(e.target.value)} /></label>
            <label>Hora<select value={hora} onChange={(e) => setHora(e.target.value)}>{HORAS.map((h) => <option key={h}>{h}</option>)}</select></label>
          </div>
          {anticipo > 0 && <small>Uno de tus productos se pide con {anticipo} días de anticipación.</small>}
        </div>
        <div className="caja">
          <h2>Para la pastelería</h2>
          <label>¿Alguna alergia? (la pastelería lo verá destacado)<input value={alergia} onChange={(e) => setAlergia(e.target.value)} maxLength={120} placeholder="Ej: frutos secos" /></label>
          <label>Nota (opcional)<textarea rows={3} value={nota} onChange={(e) => setNota(e.target.value)} maxLength={300} /></label>
        </div>
      </div>

      <aside className="caja resumen" aria-label="Resumen del pedido">
        <h2>Tu pedido</h2>
        {items.map((x) => <div className="fila" key={x.tamanoId}><span>{x.cantidad} x {x.nombre}, {x.tamano}</span><span>{pesos(x.cantidad * x.precio)}</span></div>)}
        <div className="fila"><span>Despacho</span><span>{tipo === 'despacho' ? 'Se calcula al pagar' : 'Gratis (retiro)'}</span></div>
        <div className="fila" style={{ fontWeight: 700, fontSize: 18 }}><span>Productos</span><span>{pesos(subtotal)}</span></div>
        {error && <p role="alert" style={{ color: 'var(--color-error)', fontWeight: 600, margin: 0 }}>{error}</p>}
        <Boton type="submit" grande ancho disabled={enviando}>{enviando ? 'Llevándote a Webpay...' : 'Pagar con Webpay'}</Boton>
        <Link to="/carrito" style={{ textAlign: 'center', fontSize: 14 }}>Volver al carrito</Link>
      </aside>
    </Marco>
  );
}
