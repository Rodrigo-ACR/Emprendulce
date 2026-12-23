import styled from 'styled-components';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { misPacks } from '../../services/catalogo.js';
import { pesos } from '../../utils/formato.js';

/*
 * Packs sorpresa de la pastelería, SOLO PARA VER.
 * Se crean y se editan en la app (Merma Cero vive allá); aquí se ve cuántos quedan y cuándo se retiran.
 * Primero los vigentes y después los de los últimos 30 días.
 */
const Marco = styled.div`
  display: grid;
  gap: var(--esp-4);
  max-width: 900px;
  h1 { font-size: var(--tam-xl); margin: 0; }
  h2 { font-family: var(--fuente-botones); font-size: var(--tam-l); margin: var(--esp-2) 0 0; }
  .app { display: flex; gap: var(--esp-3); align-items: center; background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-3) var(--esp-4); font-size: var(--tam-s); }
  .app p { margin: 0; }
  .packs { display: grid; grid-template-columns: repeat(auto-fill, minmax(260px, 1fr)); gap: var(--esp-3); }
  .pack { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-2); }
  .pack.pasado { opacity: 0.7; }
  .pack h3 { margin: 0; font-family: var(--fuente-botones); font-size: var(--tam-m); }
  .pack p { margin: 0; font-size: var(--tam-s); color: var(--color-texto-suave); }
  .precios { display: flex; gap: var(--esp-2); align-items: baseline; }
  .precios b { font-family: var(--fuente-botones); font-size: var(--tam-l); }
  .precios s { color: var(--color-texto-suave); font-size: var(--tam-s); }
  .barra { height: 8px; background: var(--color-fondo); border-radius: 999px; overflow: hidden; }
  .barra span { display: block; height: 100%; background: var(--color-primario); border-radius: 999px; }
  .fila { display: flex; justify-content: space-between; font-size: var(--tam-s); }
  .etiqueta { justify-self: start; font-size: var(--tam-xs); font-weight: 700; padding: 2px 10px; border-radius: 999px; background: #E1F5EE; color: #0F6E56; }
  .etiqueta.agotado { background: var(--color-error-fondo); color: var(--color-error); }
  .etiqueta.terminado { background: var(--color-fondo); color: var(--color-texto-suave); }
`;

// Ventana de retiro en hora de Chile: "mar 24, 18:00 a 20:00"
function ventana(desde, hasta) {
  const dia = new Intl.DateTimeFormat('es-CL', { timeZone: 'America/Santiago', weekday: 'short', day: 'numeric', month: 'short' });
  const hora = new Intl.DateTimeFormat('es-CL', { timeZone: 'America/Santiago', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
  return `${dia.format(new Date(desde))}, ${hora.format(new Date(desde))} a ${hora.format(new Date(hasta))}`;
}

/** Una tarjeta de pack: precios, vendidos de cuántos y la ventana de retiro. */
function Pack({ k }) {
  const vendidos = Number(k.vendidos) || 0;
  const estado = !k.vigente ? ['terminado', 'Terminado'] : k.disponibles === 0 ? ['agotado', 'Agotado'] : ['', 'Vigente'];
  return (
    <article className={`pack${k.vigente ? '' : ' pasado'}`}>
      <span className={`etiqueta ${estado[0]}`}>{estado[1]}</span>
      <h3>{k.titulo}</h3>
      {k.descripcion && <p>{k.descripcion}</p>}
      <div className="precios"><b>{pesos(k.precio)}</b><s>{pesos(k.precio_original)}</s></div>
      <div className="fila"><span>Vendidos</span><b>{vendidos} de {k.cantidad}</b></div>
      <div className="barra" aria-hidden="true"><span style={{ width: `${(vendidos / Math.max(1, k.cantidad)) * 100}%` }} /></div>
      <p>Retiro: {ventana(k.retiro_desde, k.retiro_hasta)}</p>
    </article>
  );
}

export default function PanelPacks() {
  const { datos, error, cargando, recargar } = useDatos(() => misPacks(), []);
  if (cargando) return <Cargando texto="Buscando tus packs..." />;
  if (error) return <Estado texto="No pudimos cargar tus packs." alReintentar={recargar} />;
  const vigentes = datos.filter((k) => k.vigente);
  const pasados = datos.filter((k) => !k.vigente);
  return (
    <Marco>
      <h1>Packs sorpresa</h1>
      <div className="app">
        <Icono nombre="candado" tam={22} />
        <p>Los packs se crean y se editan en la app, en <b>Merma Cero</b>. Aquí puedes ver cómo van.</p>
      </div>
      <h2>Vigentes</h2>
      {vigentes.length ? <div className="packs">{vigentes.map((k) => <Pack key={k.id} k={k} />)}</div> : <Estado texto="No tienes packs vigentes." />}
      {pasados.length > 0 && (
        <>
          <h2>Últimos 30 días</h2>
          <div className="packs">{pasados.map((k) => <Pack key={k.id} k={k} />)}</div>
        </>
      )}
    </Marco>
  );
}
