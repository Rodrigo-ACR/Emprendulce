import { useRef, useState } from 'react';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Imagen from '../../components/Imagen/Imagen.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { useArchivoPrivado } from '../../hooks/useArchivoPrivado.js';
import { postulacionesAdmin, decidirPostulacion } from '../../services/postulaciones.js';
import { fechaChile } from '../../utils/fechas.js';

const UMBRAL = 120;   // píxeles que hay que arrastrar para decidir

const Marco = styled.div`
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: var(--esp-5);
  align-items: start;
  h1 { font-size: 30px; }
  .sub { color: var(--color-texto-suave); margin: 4px 0 var(--esp-4); }
  aside { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-2); }
  aside h2 { font-family: var(--fuente-botones); font-size: var(--tam-m); }
  .decision { display: flex; justify-content: space-between; gap: 8px; font-size: var(--tam-s); border-top: 1px solid var(--color-borde); padding-top: 6px; }
  @media (max-width: 900px) { grid-template-columns: minmax(0, 1fr); }
`;
const Tarjeta = styled.article`
  position: relative;
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-xl);
  box-shadow: var(--sombra);
  padding: var(--esp-5);
  display: grid;
  gap: var(--esp-3);
  touch-action: pan-y;
  user-select: none;
  cursor: grab;
  transition: ${(p) => (p.$arrastrando ? 'none' : 'transform 0.25s')};
  &:active { cursor: grabbing; }
  h2 { font-size: var(--tam-xl); }
  .marca { position: absolute; top: 24px; padding: 4px 14px; border: 3px solid; border-radius: 8px; font-family: var(--fuente-botones); font-weight: 800; font-size: 20px; pointer-events: none; }
  .si { right: 24px; color: #2F7D5D; transform: rotate(8deg); }
  .no { left: 24px; color: var(--color-error); transform: rotate(-8deg); }
  dl { display: grid; grid-template-columns: 130px 1fr; gap: 4px var(--esp-3); margin: 0; font-size: var(--tam-s); }
  dt { color: var(--color-texto-suave); }
  dd { margin: 0; font-weight: 600; overflow-wrap: anywhere; }
  .fotos { display: grid; grid-template-columns: repeat(auto-fill, minmax(96px, 1fr)); gap: var(--esp-2); }
  .fotos > span { aspect-ratio: 1; border-radius: var(--radio-m); overflow: hidden; background: var(--color-fondo); display: block; }
  .aviso { background: var(--color-aviso-fondo); border-radius: var(--radio-s); padding: 4px 10px; font-size: var(--tam-s); }
  .botones { display: flex; gap: var(--esp-3); justify-content: center; flex-wrap: wrap; }
  @media (max-width: 520px) { padding: var(--esp-4); dl { grid-template-columns: 1fr; } }
`;
const Campo = styled.label`
  display: grid;
  gap: 4px;
  text-align: left;
  font-size: var(--tam-s);
  font-weight: 600;
  textarea, input { border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2) var(--esp-3); font: inherit; font-weight: 400; background: var(--color-fondo); }
`;

// Una foto privada de la postulación (se descarga con el token del admin)
function FotoPrivada({ ruta, alt }) {
  const { url, error } = useArchivoPrivado(ruta);
  if (error) return <span style={{ display: 'grid', placeItems: 'center', fontSize: 12 }}>No cargó</span>;
  return url ? <Imagen src={url} alt={alt} /> : null;
}

// Botón para abrir la resolución sanitaria (PDF o foto) en otra pestaña
function VerDocumento({ ruta }) {
  const { url, error } = useArchivoPrivado(ruta);
  if (error) return <span>No se pudo abrir</span>;
  return <Boton as="a" href={url || undefined} target="_blank" rel="noopener noreferrer" variante="contorno" aria-disabled={!url}>{url ? 'Ver resolución sanitaria' : 'Cargando...'}</Boton>;
}

export default function AdminPostulaciones() {
  const pendientes = useDatos(() => postulacionesAdmin(false), []);
  const revisadas = useDatos(() => postulacionesAdmin(true), []);
  const [dx, setDx] = useState(0);                    // cuánto se arrastró la tarjeta
  const [arrastrando, setArrastrando] = useState(false);
  const [modal, setModal] = useState(null);           // 'aprobar' | 'rechazar'
  const [motivo, setMotivo] = useState('');
  const [producto, setProducto] = useState('');
  const [error, setError] = useState('');
  const [guardando, setGuardando] = useState(false);
  const inicio = useRef(0);

  if (pendientes.cargando && !pendientes.datos) return <Cargando texto="Cargando postulaciones..." />;
  if (pendientes.error) return <Estado texto={pendientes.error.message} alReintentar={pendientes.recargar} />;

  const lista = pendientes.datos.postulaciones;
  const p = lista[0];

  // --- Arrastrar la tarjeta: a la derecha aprueba, a la izquierda rechaza ---
  const empezar = (e) => {
    if (e.target.closest('button, a, input, textarea')) return;   // los botones se usan normal
    inicio.current = e.clientX;
    setArrastrando(true);
    e.currentTarget.setPointerCapture(e.pointerId);
  };
  const mover = (e) => { if (arrastrando) setDx(e.clientX - inicio.current); };
  const soltar = () => {
    if (!arrastrando) return;
    setArrastrando(false);
    if (dx > UMBRAL) abrir('aprobar');
    else if (dx < -UMBRAL) abrir('rechazar');
    setDx(0);
  };

  // Abre la confirmación (aprobar o rechazar)
  const abrir = (tipo) => { setModal(tipo); setMotivo(''); setProducto(''); setError(''); };

  // Esta parte manda la decisión y pasa a la siguiente postulación
  const decidir = async () => {
    if (modal === 'rechazar' && motivo.trim().length < 10) { setError('Escribe el motivo (le llega por correo a la postulante).'); return; }
    setGuardando(true); setError('');
    try {
      await decidirPostulacion(p.id, modal === 'aprobar'
        ? { aprobar: true, producto: producto.trim() || null }
        : { aprobar: false, motivo: motivo.trim() });
      setModal(null);
      pendientes.recargar();
      revisadas.recargar();
    } catch (e) {
      setError(e.message);
    } finally {
      setGuardando(false);
    }
  };

  return (
    <Marco>
      <section>
        <h1>Postulaciones</h1>
        <p className="sub">Arrastra a la derecha para aprobar y a la izquierda para rechazar. {lista.length > 0 && `Quedan ${lista.length}.`}</p>
        {!p ? (
          <Estado texto="No quedan postulaciones por revisar." />
        ) : (
          <Tarjeta $arrastrando={arrastrando} style={{ transform: `translateX(${dx}px) rotate(${dx / 30}deg)` }}
            onPointerDown={empezar} onPointerMove={mover} onPointerUp={soltar} onPointerCancel={soltar} aria-label={`Postulación ${p.numero}`}>
            {dx > 40 && <span className="marca si" style={{ opacity: Math.min(1, dx / UMBRAL) }}>APROBAR</span>}
            {dx < -40 && <span className="marca no" style={{ opacity: Math.min(1, -dx / UMBRAL) }}>RECHAZAR</span>}
            <div>
              <small style={{ color: 'var(--color-texto-suave)' }}>{p.numero}, recibida el {fechaChile(p.creado_en)}</small>
              <h2>{p.nombre_pasteleria}</h2>
            </div>
            {p.rechazos_previos > 0 && <p className="aviso">Esta persona ya tuvo {p.rechazos_previos} postulación(es) rechazada(s).</p>}
            <dl>
              <dt>Dueña</dt><dd>{p.duena}</dd>
              <dt>Contacto</dt><dd>{p.correo}{p.telefono && `, ${p.telefono}`}</dd>
              <dt>RUT</dt><dd>{p.rut}</dd>
              <dt>Dirección</dt><dd>{p.direccion ? `${p.direccion}, ` : ''}{p.comuna}</dd>
              {p.descripcion && <><dt>Qué hace mejor</dt><dd>{p.descripcion}</dd></>}
            </dl>
            {p.fotos.length > 0 && (
              <div className="fotos" aria-label="Fotos de productos">
                {p.fotos.map((r, i) => <span key={r}><FotoPrivada ruta={r} alt={`Producto ${i + 1}`} /></span>)}
                {p.foto_local && <span title="Foto en su local"><FotoPrivada ruta={p.foto_local} alt="Foto en su local" /></span>}
              </div>
            )}
            <div className="botones">
              {p.resolucion_sanitaria ? <VerDocumento ruta={p.resolucion_sanitaria} /> : <span className="aviso">Sin resolución sanitaria</span>}
            </div>
            <div className="botones">
              <Boton variante="peligro" onClick={() => abrir('rechazar')}><Icono nombre="eliminar" tam={18} />Rechazar</Boton>
              <Boton onClick={() => abrir('aprobar')}><Icono nombre="check" tam={18} />Aprobar</Boton>
            </div>
          </Tarjeta>
        )}
      </section>

      {/* Historial de las últimas decisiones */}
      <aside aria-label="Historial">
        <h2>Historial</h2>
        {revisadas.datos?.postulaciones.length ? revisadas.datos.postulaciones.slice(0, 8).map((r) => (
          <div className="decision" key={r.id}>
            <span>{r.nombre_pasteleria}</span>
            <b style={{ color: r.estado === 'aprobada' ? '#2F7D5D' : 'var(--color-error)' }}>{r.estado === 'aprobada' ? 'Aprobada' : 'Rechazada'}</b>
          </div>
        )) : <small>Aún no hay decisiones.</small>}
      </aside>

      <Modal abierto={!!modal} alCerrar={() => !guardando && setModal(null)} titulo={modal === 'aprobar' ? 'Aprobar postulación' : 'Rechazar postulación'}>
        {p && modal && (
          <div style={{ display: 'grid', gap: 12, textAlign: 'center' }}>
            <h2 style={{ fontSize: 22 }}>{modal === 'aprobar' ? `¿Aprobar ${p.nombre_pasteleria}?` : `¿Rechazar ${p.nombre_pasteleria}?`}</h2>
            {modal === 'aprobar' ? (
              <>
                <p style={{ margin: 0, color: 'var(--color-texto-suave)' }}>Se crea su tienda y su cuenta pasa a pastelería. Le llega la carta de bienvenida por correo.</p>
                <Campo>¿Qué producto te conquistó? (opcional, va en la carta)
                  <input value={producto} onChange={(e) => setProducto(e.target.value)} maxLength={60} placeholder="queque de naranja" />
                </Campo>
              </>
            ) : (
              <Campo>Motivo (le llega por correo)
                <textarea rows={4} value={motivo} onChange={(e) => { setMotivo(e.target.value); setError(''); }} maxLength={500}
                  placeholder="Falta la resolución sanitaria vigente del local." />
              </Campo>
            )}
            {error && <p role="alert" style={{ margin: 0, color: 'var(--color-error)', fontWeight: 600 }}>{error}</p>}
            <Boton ancho variante={modal === 'aprobar' ? 'primario' : 'peligro'} onClick={decidir} disabled={guardando}>
              {guardando ? 'Guardando...' : modal === 'aprobar' ? 'Sí, aprobar' : 'Sí, rechazar'}
            </Boton>
            <Boton variante="texto" onClick={() => setModal(null)} disabled={guardando}>Cancelar</Boton>
          </div>
        )}
      </Modal>
    </Marco>
  );
}
