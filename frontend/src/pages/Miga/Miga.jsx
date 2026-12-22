import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import styled, { keyframes } from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import TarjetaProducto from '../../components/TarjetaProducto/TarjetaProducto.jsx';
import Papelito from '../../components/Papelito/Papelito.jsx';
import { useSesion } from '../../hooks/useSesion.jsx';
import { inicioMiga, escribirAMiga, nuevaConversacion } from '../../services/miga.js';

const LARGO_MAXIMO = 500;

const Marco = styled.div`
  max-width: 820px;
  margin: 0 auto;
  display: grid;
  grid-template-columns: minmax(0, 1fr);   /* sin esto, un texto largo ensancha la página en el celular */
  grid-template-rows: auto 1fr auto;
  min-height: calc(100vh - var(--alto-barra) - 2 * var(--esp-6));
  gap: var(--esp-3);
`;
const Cabecera = styled.header`
  display: flex;
  align-items: center;
  gap: var(--esp-3);
  flex-wrap: wrap;
  h1 { font-size: var(--tam-xl); }
  .quien { display: grid; }
  .quien small { color: var(--color-texto-suave); }
  .derecha { margin-left: auto; display: flex; gap: var(--esp-2); align-items: center; flex-wrap: wrap; }
`;
const Lista = styled.div`
  display: flex;
  flex-direction: column;
  gap: var(--esp-4);
  padding: var(--esp-2) 0;
`;
const Fila = styled.div`
  display: flex;
  gap: var(--esp-2);
  align-items: flex-end;
  justify-content: ${(p) => (p.$mia ? 'flex-end' : 'flex-start')};
  .avatar { flex: none; }
  .columna { display: grid; gap: var(--esp-2); max-width: min(620px, 88%); }
`;
const Burbuja = styled.div`
  padding: var(--esp-3) var(--esp-4);
  border-radius: 18px;
  line-height: 1.5;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  background: ${(p) => (p.$mia ? 'var(--color-primario)' : 'var(--color-blanco)')};
  color: ${(p) => (p.$mia ? 'var(--color-blanco)' : 'var(--color-texto)')};
  border: 1px solid ${(p) => (p.$mia ? 'var(--color-primario)' : 'var(--color-borde)')};
  border-bottom-${(p) => (p.$mia ? 'right' : 'left')}-radius: 4px;
  &.error { border-color: var(--color-error); }
`;
const Tarjetas = styled.div`
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--esp-3);
`;
const Fuentes = styled.p`
  margin: 0;
  font-size: var(--tam-xs);
  color: var(--color-texto-suave);
  a { color: var(--color-primario); }
`;
const salto = keyframes`0%, 80%, 100% { opacity: .25; transform: translateY(0); } 40% { opacity: 1; transform: translateY(-3px); }`;
const Escribiendo = styled.span`
  display: inline-flex;
  gap: 4px;
  i { width: 7px; height: 7px; border-radius: 50%; background: var(--color-texto-suave); animation: ${salto} 1.2s infinite; }
  i:nth-child(2) { animation-delay: .15s; } i:nth-child(3) { animation-delay: .3s; }
`;
const Sugerencias = styled.div`
  display: flex;
  flex-wrap: wrap;
  gap: var(--esp-2);
  button { border: 1.5px solid var(--color-borde); background: var(--color-blanco); border-radius: var(--radio-pildora); padding: 8px 14px; font-size: var(--tam-s); }
  button:hover { border-color: var(--color-primario); }
`;
const Caja = styled.form`
  position: sticky;
  bottom: 0;
  background: var(--color-fondo);
  padding: var(--esp-3) 0;
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  gap: 4px;
  .fila { display: flex; gap: var(--esp-2); align-items: flex-end; }
  textarea { flex: 1; min-width: 0; resize: none; min-height: 48px; max-height: 140px; border: 1.5px solid var(--color-borde); border-radius: var(--radio-l); padding: 12px 16px; background: var(--color-blanco); font: inherit; }
  textarea:focus { outline: none; border-color: var(--color-primario); box-shadow: var(--foco); }
  small { color: var(--color-texto-suave); font-size: var(--tam-xs); display: flex; justify-content: space-between; gap: 8px; flex-wrap: wrap; }
`;

// Nombre amable de cada fuente del RAG
const FUENTE = { preguntas: 'preguntas frecuentes', politicas: 'políticas de Emprendulce', pasteleria: 'datos de la pastelería', receta: 'recetario de Miga' };

// Un mensaje de Miga: su burbuja, las tarjetas de productos y de dónde sacó la información
function MensajeMiga({ m }) {
  return (
    <Fila>
      <span className="avatar"><Icono carpeta="svg-logos" nombre="miga" tam={36} /></span>
      <div className="columna">
        <Burbuja className={m.error ? 'error' : ''} role={m.error ? 'alert' : undefined}>{m.texto}</Burbuja>
        {/* Si Miga encontró una receta, va en el papelito */}
        {m.receta && <Papelito receta={m.receta} />}
        {m.tarjetas?.length > 0 && <Tarjetas>{m.tarjetas.map((t) => <TarjetaProducto key={t.id} p={t} />)}</Tarjetas>}
        {m.fuentes?.length > 0 && (
          <Fuentes>
            Según: {m.fuentes.map((f, i) => (
              <span key={f.titulo}>{i > 0 && ', '}{f.slug ? <Link to={`/p/${f.slug}`}>{f.titulo}</Link> : f.titulo} ({FUENTE[f.fuente] || f.fuente})</span>
            ))}
          </Fuentes>
        )}
      </div>
    </Fila>
  );
}

export default function Miga() {
  const { usuario, cargando: cargandoSesion } = useSesion();
  const [inicio, setInicio] = useState(null);
  const [mensajes, setMensajes] = useState([]);   // { de: 'yo' | 'miga', texto, tarjetas, fuentes, error }
  const [texto, setTexto] = useState('');
  const [pensando, setPensando] = useState(false);
  const [restantes, setRestantes] = useState(null);
  const final = useRef(null);
  const campo = useRef(null);

  // Esta parte trae el saludo y las sugerencias cuando hay sesión
  useEffect(() => {
    if (!usuario) return;
    inicioMiga()
      .then((d) => { setInicio(d); setRestantes(d.restantes); setMensajes([{ de: 'miga', texto: d.saludo }]); })
      .catch((e) => setMensajes([{ de: 'miga', texto: e.message, error: true }]));
  }, [usuario]);

  // Cada mensaje nuevo baja la vista hasta el final
  useEffect(() => { final.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }); }, [mensajes, pensando]);

  // Envía un mensaje: lo muestra al tiro, espera a Miga y agrega su respuesta (o el error)
  const enviar = async (contenido) => {
    const limpio = contenido.trim().slice(0, LARGO_MAXIMO);
    if (!limpio || pensando) return;
    setMensajes((ms) => [...ms, { de: 'yo', texto: limpio }]);
    setTexto('');
    setPensando(true);
    try {
      const r = await escribirAMiga(limpio);
      setMensajes((ms) => [...ms, { de: 'miga', texto: r.texto, tarjetas: r.tarjetas, fuentes: r.fuentes, receta: r.receta }]);
      setRestantes(r.restantes);
    } catch (e) {
      setMensajes((ms) => [...ms, { de: 'miga', texto: e.message, error: true }]);
    } finally {
      setPensando(false);
      campo.current?.focus();
    }
  };

  // Enter envía; Shift + Enter hace un salto de línea
  const alTeclear = (e) => {
    if (e.key === 'Enter' && !e.shiftKey) { e.preventDefault(); enviar(texto); }
  };

  // Empieza de cero: borra la memoria corta de Miga y la pantalla
  const reiniciar = async () => {
    try { await nuevaConversacion(); } catch { /* si falla, igual se limpia la pantalla */ }
    setMensajes(inicio ? [{ de: 'miga', texto: inicio.saludo }] : []);
  };

  if (cargandoSesion) return <Cargando />;

  // Sin sesión: Miga se presenta y pide ingresar (cuida el cupo gratis y permite ver los pedidos de cada una)
  if (!usuario) {
    return (
      <Marco style={{ placeItems: 'center', textAlign: 'center' }}>
        <div style={{ display: 'grid', gap: 16, justifyItems: 'center', maxWidth: 460 }}>
          <Icono carpeta="svg-logos" nombre="miga" tam={120} />
          <h1 style={{ fontSize: 36 }}>Hola, soy Miga</h1>
          <p style={{ margin: 0 }}>Te ayudo a encontrar el producto perfecto, comparar pastelerías y ver cómo va tu pedido. Para conversar, ingresa a tu cuenta.</p>
          <Boton as={Link} to="/ingresar" state={{ volver: '/miga' }} grande>Ingresar</Boton>
          <Link to="/registro" style={{ color: 'var(--color-primario)' }}>Crear cuenta</Link>
        </div>
      </Marco>
    );
  }

  return (
    <Marco>
      <Cabecera>
        <Icono carpeta="svg-logos" nombre="miga" tam={52} />
        <div className="quien">
          <h1>Miga</h1>
          <small>Tu asistente de Emprendulce</small>
        </div>
        <div className="derecha">
          {inicio?.modo === 'prueba' && <Chip tipo="aviso" title="Miga responde sin inteligencia artificial hasta que se configure la llave de Groq">Modo prueba</Chip>}
          <Boton variante="texto" onClick={reiniciar} disabled={pensando}>Nueva conversación</Boton>
        </div>
      </Cabecera>

      <Lista aria-live="polite" aria-label="Conversación con Miga">
        {mensajes.map((m, i) => (m.de === 'yo'
          ? <Fila key={i} $mia><div className="columna"><Burbuja $mia>{m.texto}</Burbuja></div></Fila>
          : <MensajeMiga key={i} m={m} />))}
        {pensando && (
          <Fila>
            <span className="avatar"><Icono carpeta="svg-logos" nombre="miga" tam={36} /></span>
            <Burbuja aria-label="Miga está escribiendo"><Escribiendo><i /><i /><i /></Escribiendo></Burbuja>
          </Fila>
        )}
        {/* Sugerencias al empezar */}
        {mensajes.length <= 1 && inicio?.sugerencias && (
          <Sugerencias>{inicio.sugerencias.map((s) => <button key={s} type="button" onClick={() => enviar(s)}>{s}</button>)}</Sugerencias>
        )}
        <div ref={final} />
      </Lista>

      <Caja onSubmit={(e) => { e.preventDefault(); enviar(texto); }}>
        <div className="fila">
          <textarea ref={campo} rows={1} value={texto} maxLength={LARGO_MAXIMO} onChange={(e) => setTexto(e.target.value)}
            onKeyDown={alTeclear} placeholder="Escríbele a Miga..." aria-label="Mensaje para Miga" disabled={restantes === 0} />
          <Boton type="submit" disabled={pensando || !texto.trim() || restantes === 0}>Enviar</Boton>
        </div>
        <small>
          <span>Miga puede equivocarse. Revisa precios y detalles en cada producto.</span>
          <span>{texto.length}/{LARGO_MAXIMO}{restantes !== null && `, te quedan ${restantes} mensajes hoy`}</span>
        </small>
      </Caja>
    </Marco>
  );
}
