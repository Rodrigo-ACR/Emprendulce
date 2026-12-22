import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { verPagoSimulado, decidirPagoSimulado } from '../../services/pedidos.js';
import { pesos } from '../../utils/formato.js';

// Página del MODO SIMULADO: reemplaza a Webpay cuando no hay conexión con Transbank.
// Dice claramente que es una prueba y que no se cobra nada.
const Caja = styled.div`
  max-width: 440px;
  margin: 0 auto;
  background: var(--color-blanco);
  border: 2px dashed var(--color-acento);
  border-radius: var(--radio-xl);
  padding: var(--esp-6);
  display: grid;
  gap: var(--esp-3);
  text-align: center;
  .aviso { background: var(--color-aviso-fondo); border-radius: var(--radio-m); padding: var(--esp-2); font-size: var(--tam-s); font-weight: 600; }
  .monto { font-family: var(--fuente-botones); font-size: 40px; font-weight: 700; }
`;

export default function PagoSimulado() {
  const [params] = useSearchParams();
  const token = params.get('token') || '';
  const ir = useNavigate();
  const { datos, error, cargando } = useDatos(() => verPagoSimulado(token), [token]);
  const [enviando, setEnviando] = useState(false);

  // Aprueba o rechaza el pago de prueba y va al seguimiento con el resultado
  const decidir = async (aprobar) => {
    setEnviando(true);
    try {
      const r = await decidirPagoSimulado(token, aprobar);
      ir(`/pedido/${encodeURIComponent(r.codigo)}?pago=${r.resultado}`, { replace: true });
    } catch {
      setEnviando(false);
    }
  };

  if (cargando) return <Cargando />;
  if (error) return <Estado texto={error.message} />;
  return (
    <Caja>
      <div className="aviso">Pago de prueba: no se cobra nada. Con Webpay activado, aquí aparece el formulario de Transbank.</div>
      <div style={{ justifySelf: 'center' }}><Icono nombre="candado" tam={48} /></div>
      <p style={{ margin: 0 }}>Pedido {datos.codigo} en {datos.pasteleria}</p>
      <div className="monto">{pesos(datos.monto)}</div>
      <Boton grande ancho onClick={() => decidir(true)} disabled={enviando}>Aprobar pago</Boton>
      <Boton grande ancho variante="contorno" onClick={() => decidir(false)} disabled={enviando}>Rechazar pago</Boton>
    </Caja>
  );
}
