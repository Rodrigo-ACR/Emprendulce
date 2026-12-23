import { useCallback, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import Estrellas from '../../components/Estrellas/Estrellas.jsx';
import Avatar from '../../components/Avatar/Avatar.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import { emocion } from '../../utils/emoticones.js';
import { misResenas, responderResena, quitarRespuesta } from '../../services/catalogo.js';

/*
 * Reseñas de la pastelería: las ve todas y responde cada una.
 * - Arriba el resumen (promedio, total y cuántas faltan por responder) y el filtro.
 * - Cada reseña con su respuesta; "Responder" o "Editar" abre el cuadro de texto ahí mismo.
 * La respuesta se ve en la página pública, bajo la reseña.
 */
const Marco = styled.div`
  display: grid;
  gap: var(--esp-4);
  max-width: 860px;
  h1 { font-size: var(--tam-xl); margin: 0; }
  .resumen { display: flex; gap: var(--esp-3); flex-wrap: wrap; }
  .dato { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-3) var(--esp-4); min-width: 150px; }
  .dato b { display: block; font-size: var(--tam-xl); font-family: var(--fuente-titulos); }
  .dato span { font-size: var(--tam-s); color: var(--color-texto-suave); }
  .dato.pendiente b { color: var(--color-primario); }
  .filtro { display: flex; gap: var(--esp-2); }
  .filtro button { border: 1.5px solid var(--color-borde); background: var(--color-blanco); border-radius: 999px; padding: 6px 14px; font-weight: 600; cursor: pointer; color: var(--color-texto); }
  .filtro button[aria-pressed='true'] { border-color: var(--color-primario); background: #fff5f7; color: var(--color-primario); }
  .resena { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-2); }
  .resena.sin { border-left: 4px solid var(--color-primario); }
  .cabeza { display: flex; align-items: center; gap: var(--esp-3); flex-wrap: wrap; }
  .cabeza .quien { display: grid; }
  .cabeza small { color: var(--color-texto-suave); }
  .nota { display: flex; align-items: center; gap: 6px; margin-left: auto; font-size: var(--tam-s); font-weight: 600; color: var(--color-texto-suave); }
  .texto { margin: 0; }
  .vacio { color: var(--color-texto-suave); font-style: italic; margin: 0; font-size: var(--tam-s); }
  .respuesta { border-left: 3px solid var(--color-primario); background: var(--color-fondo); border-radius: 0 var(--radio-m) var(--radio-m) 0; padding: var(--esp-2) var(--esp-3); font-size: var(--tam-s); }
  .respuesta b { font-family: var(--fuente-botones); font-size: var(--tam-xs); color: var(--color-primario); }
  .respuesta p { margin: 2px 0 0; white-space: pre-line; }
  textarea { width: 100%; box-sizing: border-box; border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2) var(--esp-3); background: var(--color-fondo); font: inherit; resize: vertical; }
  textarea:focus { outline: none; border-color: var(--color-primario); box-shadow: var(--foco); }
  .acciones { display: flex; gap: var(--esp-2); align-items: center; flex-wrap: wrap; }
  .contador { margin-left: auto; font-size: var(--tam-xs); color: var(--color-texto-suave); }
  .enlace { background: none; border: none; padding: 0; color: var(--color-primario); font-weight: 600; font-size: var(--tam-s); cursor: pointer; }
  .enlace.peligro { color: var(--color-error); }
  .error { color: var(--color-error); font-weight: 600; font-size: var(--tam-s); margin: 0; }
`;

// Ideas para empezar a escribir (se pueden cambiar antes de enviar)
const SUGERENCIAS = {
  buena: '¡Muchas gracias por tu reseña! Nos alegra mucho que te haya gustado. Te esperamos pronto.',
  mala: 'Lamentamos que tu experiencia no haya sido la mejor. Gracias por contarnos, nos ayuda a mejorar. Escríbenos para que lo conversemos.',
};

/** Una reseña con su respuesta y el cuadro para responder o editar. */
function Resena({ r, alCambiar }) {
  const [abierta, setAbierta] = useState(false);
  const [texto, setTexto] = useState(r.respuesta || '');
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState(null);

  // 1. Abrir el cuadro: si no hay respuesta, parte con una sugerencia según las estrellas
  const abrir = () => { setTexto(r.respuesta || (r.estrellas >= 4 ? SUGERENCIAS.buena : SUGERENCIAS.mala)); setError(null); setAbierta(true); };
  // 2. Enviar: el servidor limpia el texto y devuelve la reseña ya guardada
  const enviar = async () => {
    const t = texto.trim();
    if (t.length < 2) { setError('Escribe una respuesta.'); return; }
    setGuardando(true); setError(null);
    try { alCambiar(await responderResena(r.id, t)); setAbierta(false); } catch (e) { setError(e.message); } finally { setGuardando(false); }
  };
  // 3. Quitar la respuesta
  const quitar = async () => {
    setGuardando(true); setError(null);
    try { alCambiar(await quitarRespuesta(r.id)); setTexto(''); } catch (e) { setError(e.message); } finally { setGuardando(false); }
  };

  return (
    <article className={`resena${r.respuesta ? '' : ' sin'}`}>
      <div className="cabeza">
        <Avatar nombre={r.avatar} colores={r.colores} tam={40} />
        <span className="quien"><b>{r.autora}</b><small>{r.producto ? `${r.producto}, ` : ''}{r.fecha}</small></span>
        <span className="nota">
          <Estrellas promedio={r.estrellas} id={`pr-${r.id}`} />
          <Icono carpeta="svg-emoticones" nombre={emocion(r.estrellas).cara} tam={20} />
          {emocion(r.estrellas).nota}
        </span>
      </div>
      {r.texto ? <p className="texto">{r.texto}</p> : <p className="vacio">Dejó solo las estrellas.</p>}

      {!abierta && r.respuesta && (
        <div className="respuesta"><b>Tu respuesta{r.respondidaEn ? `, ${r.respondidaEn}` : ''}</b><p>{r.respuesta}</p></div>
      )}
      {abierta ? (
        <>
          <label htmlFor={`resp-${r.id}`} className="vacio" style={{ fontStyle: 'normal' }}>Tu respuesta (se ve en tu página, bajo la reseña)</label>
          <textarea id={`resp-${r.id}`} rows={3} maxLength={600} value={texto} onChange={(e) => setTexto(e.target.value)} />
          <div className="acciones">
            <Boton onClick={enviar} disabled={guardando}>{guardando ? 'Guardando...' : 'Publicar respuesta'}</Boton>
            <Boton variante="texto" onClick={() => setAbierta(false)}>Cancelar</Boton>
            <span className="contador">{texto.length}/600</span>
          </div>
        </>
      ) : (
        <div className="acciones">
          <button type="button" className="enlace" onClick={abrir}>{r.respuesta ? 'Editar respuesta' : 'Responder'}</button>
          {r.respuesta && <button type="button" className="enlace peligro" onClick={quitar} disabled={guardando}>Quitar respuesta</button>}
        </div>
      )}
      {error && <p className="error" role="alert">{error}</p>}
    </article>
  );
}

export default function PanelResenas() {
  const panel = useOutletContext();   // para actualizar el globito del menú al responder
  const [filtro, setFiltro] = useState('todas');
  const [datos, setDatos] = useState(null);
  const [pagina, setPagina] = useState(0);
  const [error, setError] = useState(false);
  const [masCargando, setMasCargando] = useState(false);

  // 1. Carga la primera página (y de nuevo al cambiar el filtro)
  const cargar = useCallback(async () => {
    setError(false); setDatos(null); setPagina(0);
    try { setDatos(await misResenas(filtro, 0)); } catch { setError(true); }
  }, [filtro]);
  useEffect(() => { cargar(); }, [cargar]);

  if (error) return <Estado texto="No pudimos cargar tus reseñas." alReintentar={cargar} />;
  if (!datos) return <Cargando texto="Buscando tus reseñas..." />;

  // 2. "Ver más": trae la siguiente página y la suma abajo
  const verMas = async () => {
    setMasCargando(true);
    try {
      const d = await misResenas(filtro, pagina + 1);
      setDatos({ ...d, resenas: [...datos.resenas, ...d.resenas] });
      setPagina(pagina + 1);
    } finally { setMasCargando(false); }
  };
  // 3. Al responder o quitar: cambia esa reseña y ajusta el contador de pendientes
  const alCambiar = (nueva) => {
    const antes = datos.resenas.find((x) => x.id === nueva.id);
    const delta = (antes?.respuesta ? 0 : 1) - (nueva.respuesta ? 0 : 1);
    const lista = filtro === 'sin-responder' && nueva.respuesta
      ? datos.resenas.filter((x) => x.id !== nueva.id)
      : datos.resenas.map((x) => (x.id === nueva.id ? nueva : x));
    setDatos({ ...datos, sinResponder: Math.max(0, datos.sinResponder - delta), resenas: lista });
    panel?.recargar?.();
  };

  return (
    <Marco>
      <h1>Reseñas</h1>
      <div className="resumen">
        <div className="dato"><b>{Number(datos.promedio).toFixed(1).replace('.', ',')}</b><span>Promedio</span></div>
        <div className="dato"><b>{datos.total}</b><span>{datos.total === 1 ? 'Reseña' : 'Reseñas'}</span></div>
        <div className={`dato${datos.sinResponder ? ' pendiente' : ''}`}><b>{datos.sinResponder}</b><span>Sin responder</span></div>
      </div>
      <div className="filtro" role="group" aria-label="Qué reseñas ver">
        <button type="button" aria-pressed={filtro === 'todas'} onClick={() => setFiltro('todas')}>Todas</button>
        <button type="button" aria-pressed={filtro === 'sin-responder'} onClick={() => setFiltro('sin-responder')}>Sin responder</button>
      </div>
      {datos.resenas.length === 0
        ? <Estado texto={filtro === 'sin-responder' ? '¡Respondiste todas tus reseñas!' : 'Todavía no tienes reseñas.'} />
        : datos.resenas.map((r) => <Resena key={r.id} r={r} alCambiar={alCambiar} />)}
      {datos.hayMas && <Boton variante="contorno" onClick={verMas} disabled={masCargando}>{masCargando ? 'Cargando...' : 'Ver más'}</Boton>}
    </Marco>
  );
}
