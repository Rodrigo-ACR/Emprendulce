import { useEffect, useRef, useState } from 'react';
import styled from 'styled-components';
import Boton from '../Boton/Boton.jsx';
import Icono from '../Icono/Icono.jsx';
import RespuestaPasteleria from '../RespuestaPasteleria/RespuestaPasteleria.jsx';
import { CARAS, NOTAS } from '../../utils/emoticones.js';
import { opinarPedido } from '../../services/pedidos.js';

/*
 * "¿Qué tal estuvo?": la clienta opina de su pedido entregado.
 * - 5 caritas (de "Muy malo" a "¡Increíble!") que son las estrellas.
 * - De qué producto opina (si el pedido trae más de uno) y un comentario opcional.
 * Si ya opinó, muestra su opinión y la respuesta de la pastelería.
 * El correo 08 trae un enlace con #opinar que baja directo aquí.
 */
const Caja = styled.section`
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-l);
  padding: var(--esp-4);
  display: grid;
  gap: var(--esp-3);
  scroll-margin-top: 90px;
  h2 { font-size: var(--tam-l); margin: 0; }
  .caras { display: flex; gap: var(--esp-2); flex-wrap: wrap; }
  .cara { display: grid; justify-items: center; gap: 4px; border: 2px solid var(--color-borde); background: var(--color-blanco); border-radius: var(--radio-m); padding: 8px 10px; cursor: pointer; font-size: var(--tam-xs); font-weight: 600; color: var(--color-texto-suave); min-width: 76px; }
  .cara[aria-checked='true'] { border-color: var(--color-primario); background: #fff5f7; color: var(--color-texto); }
  .cara:focus-visible { outline: 2px solid var(--color-primario); outline-offset: 2px; }
  label { display: grid; gap: 4px; font-weight: 600; font-size: var(--tam-s); }
  select, textarea { border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2) var(--esp-3); background: var(--color-fondo); font: inherit; font-weight: 400; width: 100%; box-sizing: border-box; }
  select { height: 44px; }
  .contador { justify-self: end; font-size: var(--tam-xs); color: var(--color-texto-suave); font-weight: 400; }
  .error { color: var(--color-error); font-weight: 600; margin: 0; font-size: var(--tam-s); }
  .gracias { display: flex; align-items: center; gap: var(--esp-2); }
  .gracias p { margin: 0; }
`;

export default function OpinarPedido({ codigo, pasteleria, puedeOpinar, resena, productos = [], alOpinar }) {
  const [estrellas, setEstrellas] = useState(0);
  const [producto, setProducto] = useState(productos[0]?.id || '');
  const [texto, setTexto] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [error, setError] = useState(null);
  const caja = useRef(null);

  // 1. Si se llegó con #opinar (desde el correo), baja hasta aquí
  useEffect(() => {
    if (window.location.hash === '#opinar') caja.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  }, []);

  // 2. Ya opinó: su opinión y la respuesta de la pastelería
  if (resena) {
    return (
      <Caja id="opinar" ref={caja} aria-labelledby="t-opinion">
        <h2 id="t-opinion">Tu opinión</h2>
        <div className="gracias">
          <Icono carpeta="svg-emoticones" nombre={CARAS[resena.estrellas]} tam={36} />
          <p><b>{NOTAS[resena.estrellas]}</b>{resena.texto ? `: ${resena.texto}` : ''}</p>
        </div>
        <RespuestaPasteleria texto={resena.respuesta} nombre={pasteleria} />
      </Caja>
    );
  }
  if (!puedeOpinar) return null;

  // 3. Enviar: el servidor revisa que sea su pedido y que esté entregado
  const enviar = async (e) => {
    e.preventDefault();
    if (!estrellas) { setError('Elige una carita.'); return; }
    setEnviando(true); setError(null);
    try {
      await opinarPedido(codigo, { estrellas, texto: texto.trim() || null, productoId: producto || null });
      alOpinar?.();
    } catch (err) {
      setError(err.message);
    } finally {
      setEnviando(false);
    }
  };

  return (
    <Caja as="form" id="opinar" ref={caja} onSubmit={enviar} aria-labelledby="t-opinar" noValidate>
      <h2 id="t-opinar">¿Qué tal estuvo?</h2>
      <div className="caras" role="radiogroup" aria-label="Tu nota">
        {[1, 2, 3, 4, 5].map((n) => (
          <button key={n} type="button" role="radio" aria-checked={estrellas === n} className="cara" onClick={() => setEstrellas(n)}>
            <Icono carpeta="svg-emoticones" nombre={CARAS[n]} tam={34} />{NOTAS[n]}
          </button>
        ))}
      </div>
      {productos.length > 1 && (
        <label>¿De qué producto opinas?
          <select value={producto} onChange={(e) => setProducto(e.target.value)}>
            {productos.map((x) => <option key={x.id} value={x.id}>{x.nombre}</option>)}
          </select>
        </label>
      )}
      <label>Cuéntale a otras clientas (opcional)
        <textarea rows={3} maxLength={600} value={texto} onChange={(e) => setTexto(e.target.value)} placeholder="¿Cómo estaba el sabor? ¿Llegó bien?" />
        <span className="contador">{texto.length}/600</span>
      </label>
      {error && <p className="error" role="alert">{error}</p>}
      <Boton type="submit" disabled={enviando}>{enviando ? 'Enviando...' : 'Publicar opinión'}</Boton>
    </Caja>
  );
}
