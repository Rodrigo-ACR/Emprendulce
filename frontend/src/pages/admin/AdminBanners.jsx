import { useEffect, useRef, useState } from 'react';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import BannerPropio from '../../components/BannerCarrusel/BannerPropio.jsx';
import { listarBanners, crearBanner, cambiarBanner, fotoBanner, borrarBanner, ordenarBanners } from '../../services/archivos.js';
import { prepararFoto } from '../../utils/foto.js';

/*
 * Lista de banners de la portada (admin):
 * - Cada banner con su tipo, un interruptor para activarlo, flechas para cambiar el orden, editar y borrar (solo los propios).
 * - "Nuevo banner" abre el editor: título, texto, botón y su página, dónde va el texto, imagen y su ajuste, con vista previa.
 * - El principal se edita más abajo (su imagen y ajuste); el de la pastelería del momento se arma solo.
 */
const Caja = styled.section`
  display: grid;
  gap: var(--esp-3);
  padding: var(--esp-4);
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-l);
  h2 { font-size: var(--tam-l); margin: 0; }
  .cabeza { display: flex; justify-content: space-between; align-items: center; gap: var(--esp-3); flex-wrap: wrap; }
  .sub { color: var(--color-texto-suave); font-size: var(--tam-s); margin: 0; }
  .lista { display: grid; gap: var(--esp-2); list-style: none; margin: 0; padding: 0; }
  .fila {
    display: grid; grid-template-columns: 96px 1fr auto; gap: var(--esp-3); align-items: center;
    border: 1px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2);
  }
  .fila.apagado { opacity: 0.65; }
  .mini { width: 96px; height: 54px; border-radius: 8px; overflow: hidden; background: linear-gradient(120deg, var(--color-portada), var(--color-fondo)); display: grid; place-items: center; }
  .mini img { width: 100%; height: 100%; object-fit: cover; }
  .nombre { display: grid; gap: 2px; min-width: 0; }
  .nombre strong { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .nombre small { color: var(--color-texto-suave); }
  .acciones { display: flex; align-items: center; gap: 4px; flex-wrap: wrap; justify-content: flex-end; }
  .icono { border: none; background: none; width: 36px; height: 36px; border-radius: 8px; display: grid; place-items: center; cursor: pointer; }
  .icono:hover:not(:disabled) { background: var(--color-fondo); }
  .icono:disabled { opacity: 0.3; cursor: default; }
  .aviso { margin: 0; font-weight: 600; font-size: var(--tam-s); }
  .aviso.error { color: var(--color-error); }
  .aviso.ok { color: var(--color-exito); }
  @media (max-width: 640px) { .fila { grid-template-columns: 72px 1fr; } .mini { width: 72px; height: 40px; } .acciones { grid-column: 1 / -1; justify-content: flex-start; } }
`;
// Interruptor accesible (activo / apagado)
const Interruptor = styled.button`
  width: 46px; height: 26px; border-radius: 13px; border: none; position: relative; flex: none; cursor: pointer;
  background: ${(p) => (p['aria-checked'] ? 'var(--color-exito)' : 'var(--color-borde)')};
  &::after { content: ''; position: absolute; top: 3px; left: ${(p) => (p['aria-checked'] ? '23px' : '3px')}; width: 20px; height: 20px; border-radius: 50%; background: #fff; transition: left 0.15s; }
  &:disabled { opacity: 0.5; cursor: default; }
`;

const NOMBRES = { principal: 'Banner principal', momento: 'Pastelería del momento' };
const DETALLE = {
  principal: '"Lo más rico de tu barrio", con su imagen (se edita más abajo).',
  momento: 'Se arma solo: foto del local de la pastelería del momento y sus productos cambiando cada 2 segundos.',
};

export default function AdminBanners() {
  const [lista, setLista] = useState(null);
  const [aviso, setAviso] = useState(null);
  const [trabajando, setTrabajando] = useState(false);
  const [editando, setEditando] = useState(null);   // banner propio abierto en el editor ({} = nuevo)
  const [borrando, setBorrando] = useState(null);

  // 1. Carga la lista
  const cargar = () => listarBanners().then(setLista).catch((e) => setAviso({ tipo: 'error', texto: e.message }));
  useEffect(() => { cargar(); }, []);

  // Hace una acción mostrando el error del servidor si falla
  const hacer = async (accion, ok) => {
    setTrabajando(true); setAviso(null);
    try { await accion(); await cargar(); if (ok) setAviso({ tipo: 'ok', texto: ok }); }
    catch (e) { setAviso({ tipo: 'error', texto: e.message }); }
    finally { setTrabajando(false); }
  };
  // 2. Activar o apagar, mover y borrar
  const alternar = (b) => hacer(() => cambiarBanner(b.id, { activo: !b.activo }), b.activo ? 'Banner apagado.' : 'Banner activado.');
  const mover = (i, dir) => {
    const ids = lista.map((b) => b.id);
    [ids[i], ids[i + dir]] = [ids[i + dir], ids[i]];
    return hacer(() => ordenarBanners(ids));
  };
  const confirmarBorrar = () => { const b = borrando; setBorrando(null); return hacer(() => borrarBanner(b.id), 'Banner borrado.'); };

  if (!lista) return <Caja><Cargando /></Caja>;
  const propios = lista.filter((b) => b.tipo === 'propio').length;
  return (
    <Caja aria-labelledby="t-banners">
      <div className="cabeza">
        <div>
          <h2 id="t-banners">Orden y banners</h2>
          <p className="sub">Arriba de la portada se ven los activos, en este orden. Pasan solos cada 6 segundos.</p>
        </div>
        <Boton variante="contorno" onClick={() => setEditando({})} disabled={propios >= 5}>+ Nuevo banner</Boton>
      </div>
      <ol className="lista">
        {lista.map((b, i) => (
          <li key={b.id} className={`fila${b.activo ? '' : ' apagado'}`}>
            <div className="mini" aria-hidden="true">
              {b.foto ? <img src={b.foto} alt="" /> : <Icono nombre={b.tipo === 'momento' ? 'medalla-oro' : 'foto'} tam={24} />}
            </div>
            <div className="nombre">
              <strong>{b.tipo === 'propio' ? b.titulo : NOMBRES[b.tipo]}</strong>
              <small>{b.tipo === 'propio' ? (b.foto ? `Texto a la ${b.posicion === 'centro' ? 'mitad' : b.posicion}${b.boton ? `, botón "${b.boton}"` : ''}` : 'Falta la imagen') : DETALLE[b.tipo]}</small>
            </div>
            <div className="acciones">
              {b.activo ? <Chip tipo="vegano">Activo</Chip> : <Chip>Apagado</Chip>}
              <Interruptor type="button" role="switch" aria-checked={b.activo} aria-label={`${b.activo ? 'Apagar' : 'Activar'} ${b.titulo || NOMBRES[b.tipo]}`}
                onClick={() => alternar(b)} disabled={trabajando || (b.tipo === 'propio' && !b.foto)} />
              <button type="button" className="icono" onClick={() => mover(i, -1)} disabled={trabajando || i === 0} aria-label="Subir en el orden">
                <Icono carpeta="svg-flechas" nombre="arriba" tam={18} />
              </button>
              <button type="button" className="icono" onClick={() => mover(i, 1)} disabled={trabajando || i === lista.length - 1} aria-label="Bajar en el orden">
                <Icono carpeta="svg-flechas" nombre="abajo" tam={18} />
              </button>
              {b.tipo === 'propio' && (
                <>
                  <button type="button" className="icono" onClick={() => setEditando(b)} aria-label={`Editar ${b.titulo}`}><Icono nombre="editar" tam={18} /></button>
                  <button type="button" className="icono" onClick={() => setBorrando(b)} aria-label={`Borrar ${b.titulo}`}><Icono nombre="eliminar" tam={18} /></button>
                </>
              )}
            </div>
          </li>
        ))}
      </ol>
      {aviso && <p role="status" className={`aviso ${aviso.tipo}`}>{aviso.texto}</p>}

      {editando && <EditorBanner inicial={editando} alCerrar={() => setEditando(null)}
        alGuardar={async (texto) => { setEditando(null); await cargar(); setAviso({ tipo: 'ok', texto }); }} />}

      <Modal abierto={!!borrando} alCerrar={() => setBorrando(null)} titulo="¿Borrar este banner?">
        <div style={{ display: 'grid', gap: 12 }}>
          <p style={{ margin: 0 }}>Se borra "{borrando?.titulo}" y su imagen. Esto no se puede deshacer.</p>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <Boton onClick={confirmarBorrar}>Sí, borrar</Boton>
            <Boton variante="contorno" onClick={() => setBorrando(null)}>Cancelar</Boton>
          </div>
        </div>
      </Modal>
    </Caja>
  );
}

// ------------------------------------------------------------------ Editor de un banner propio

const Formulario = styled.form`
  display: grid;
  gap: var(--esp-3);
  text-align: left;
  min-width: 0;
  > * { min-width: 0; }   /* que nada empuje la ventana a ser más ancha que la pantalla */
  input { min-width: 0; width: 100%; }
  input[type='radio'], input[type='checkbox'] { width: auto; }
  label { display: grid; gap: 4px; font-weight: 600; font-size: var(--tam-s); }
  input[type='text'], input:not([type]), select { height: 42px; border: 1.5px solid var(--color-borde); border-radius: 12px; padding: 0 12px; background: var(--color-fondo); font-weight: 400; }
  .dos { display: grid; grid-template-columns: 1fr 1fr; gap: var(--esp-3); align-items: start; }
  fieldset { border: none; padding: 0; margin: 0; display: grid; gap: 6px; }
  legend { font-weight: 600; font-size: var(--tam-s); margin-bottom: 4px; }
  .opciones { display: flex; gap: var(--esp-2); flex-wrap: wrap; }
  .opciones label { display: flex; align-items: center; gap: 6px; font-weight: 400; border: 1.5px solid var(--color-borde); border-radius: 999px; padding: 6px 14px; cursor: pointer; }
  .opciones label:has(input:checked) { border-color: var(--color-primario); background: #fff5f7; }
  .barra { display: grid; grid-template-columns: 110px 1fr 44px; gap: var(--esp-2); align-items: center; font-size: var(--tam-s); }
  input[type='range'] { width: 100%; accent-color: var(--color-primario); }
  .previa { transform-origin: top left; }
  small { font-weight: 400; color: var(--color-texto-suave); }
  input[type='file'] { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }
  .error { color: var(--color-error); font-weight: 600; margin: 0; }
  @media (max-width: 560px) { .dos { grid-template-columns: 1fr; } }
`;
// Páginas sugeridas para el botón (también se puede escribir otra, siempre de Emprendulce)
const PAGINAS = ['/buscar', '/packs', '/buscar?categoria=tortas', '/buscar?categoria=kuchen', '/buscar?categoria=veganos', '/postular'];
const REGLAS = { ladoMaximo: 2000, horizontal: true, minimo: { ancho: 1000, alto: 400, mensaje: 'La imagen debe medir al menos 1000 x 400 píxeles.' } };

/** Editor con vista previa en vivo. Al guardar: crea (si es nuevo), sube la imagen (si se eligió) y guarda textos y ajuste. */
function EditorBanner({ inicial, alCerrar, alGuardar }) {
  const nuevo = !inicial.id;
  const [b, setB] = useState({
    titulo: inicial.titulo || '', texto: inicial.texto || '', boton: inicial.boton || '', enlace: inicial.enlace || '',
    posicion: inicial.posicion || 'izquierda', ajuste: inicial.ajuste || { x: 50, y: 50, zoom: 100 }, activo: inicial.activo ?? true,
  });
  const [webp, setWebp] = useState(null);                       // imagen nueva elegida (se sube al guardar)
  const [vista, setVista] = useState(inicial.foto || '');       // lo que se ve en la vista previa
  const [error, setError] = useState(null);
  const [guardando, setGuardando] = useState(false);
  const input = useRef(null);
  const poner = (k) => (e) => setB({ ...b, [k]: e.target.value });

  // Elegir la imagen: se prepara (webp, horizontal, sin datos de la cámara) y se ve al tiro en la vista previa
  const elegir = async (e) => {
    const archivo = e.target.files?.[0];
    e.target.value = '';
    if (!archivo) return;
    setError(null);
    try {
      const w = await prepararFoto(archivo, REGLAS);
      setWebp(w); setVista(URL.createObjectURL(w));
      setB((x) => ({ ...x, ajuste: { x: 50, y: 50, zoom: 100 } }));   // imagen nueva = parte centrada
    } catch (err) { setError(err.message); }
  };

  const tieneImagen = Boolean(vista);
  const listo = b.titulo.trim() && (!b.boton.trim() || b.enlace.trim());

  const guardar = async (e) => {
    e.preventDefault();
    if (!listo) return;
    setGuardando(true); setError(null);
    const datos = { titulo: b.titulo, texto: b.texto, boton: b.boton, enlace: b.enlace, posicion: b.posicion, ajuste: b.ajuste };
    try {
      // 1. Crea el banner (queda apagado) o usa el que ya existe
      const id = nuevo ? (await crearBanner(datos)).id : inicial.id;
      // 2. La imagen nueva (si se eligió). Al subirla el ajuste vuelve a centrado, por eso el paso 3 va después
      if (webp) await fotoBanner(id, webp);
      // 3. Textos y ajuste, y lo deja activo o apagado según el check (solo se puede activar con imagen)
      await cambiarBanner(id, { ...datos, activo: b.activo && tieneImagen });
      await alGuardar(nuevo ? 'Banner creado.' : 'Banner guardado.');
    } catch (err) {
      setError(err.message);
      setGuardando(false);
    }
  };

  return (
    <Modal abierto alCerrar={alCerrar} titulo={nuevo ? 'Nuevo banner' : 'Editar banner'} ancho={760}>
      <Formulario onSubmit={guardar} noValidate>
        {/* Vista previa en vivo, igual a como se ve en la portada */}
        <div aria-label="Vista previa del banner" style={{ borderRadius: 16, overflow: 'hidden' }}>
          <BannerPropio b={{ ...b, foto: vista, titulo: b.titulo || 'Título del banner' }} />
        </div>

        <div style={{ display: 'flex', gap: 8, alignItems: 'center', flexWrap: 'wrap' }}>
          <input ref={input} type="file" accept="image/jpeg,image/png,image/webp" onChange={elegir} aria-label="Elegir imagen del banner" />
          <Boton type="button" variante="contorno" onClick={() => input.current.click()}>{tieneImagen ? 'Cambiar imagen' : 'Elegir imagen'}</Boton>
          <small>Horizontal, de al menos 1000 x 400 píxeles (ideal 1600 x 600).</small>
        </div>

        {tieneImagen && (
          <fieldset>
            <legend>Acomodar la imagen</legend>
            {[['x', 'A los lados', 0, 100], ['y', 'Arriba y abajo', 0, 100], ['zoom', 'Acercar', 100, 200]].map(([k, n, min, max]) => (
              <div className="barra" key={k}>
                <span id={`b-${k}`}>{n}</span>
                <input type="range" min={min} max={max} value={b.ajuste[k]} aria-labelledby={`b-${k}`}
                       onChange={(e) => setB({ ...b, ajuste: { ...b.ajuste, [k]: Number(e.target.value) } })} />
                <span>{k === 'zoom' ? `${(b.ajuste[k] / 100).toFixed(1)}x` : `${b.ajuste[k]}%`}</span>
              </div>
            ))}
          </fieldset>
        )}

        <label>Título<input value={b.titulo} onChange={poner('titulo')} maxLength={60} placeholder="Ej: Tortas de Navidad" /></label>
        <label>Texto (opcional)<input value={b.texto} onChange={poner('texto')} maxLength={140} placeholder="Ej: Pide la tuya antes del 24" /></label>
        <div className="dos">
          <label>Botón (opcional)<input value={b.boton} onChange={poner('boton')} maxLength={24} placeholder="Ej: Ver tortas" /></label>
          <label>Página a la que lleva
            <input value={b.enlace} onChange={poner('enlace')} list="paginas-banner" maxLength={200} placeholder="/buscar?categoria=tortas" />
            <datalist id="paginas-banner">{PAGINAS.map((p) => <option key={p} value={p} />)}</datalist>
            <small>Solo páginas de Emprendulce (empiezan con /).</small>
          </label>
        </div>
        <fieldset>
          <legend>¿Dónde va el texto?</legend>
          <div className="opciones">
            {[['izquierda', 'Izquierda'], ['centro', 'Centro'], ['derecha', 'Derecha']].map(([v, n]) => (
              <label key={v}><input type="radio" name="posicion" value={v} checked={b.posicion === v} onChange={poner('posicion')} />{n}</label>
            ))}
          </div>
        </fieldset>
        <label style={{ display: 'flex', alignItems: 'center', gap: 8, fontWeight: 400 }}>
          <input type="checkbox" checked={b.activo} onChange={(e) => setB({ ...b, activo: e.target.checked })} disabled={!tieneImagen} />
          Mostrarlo en la portada {tieneImagen ? '' : '(primero elige la imagen)'}
        </label>
        {error && <p role="alert" className="error">{error}</p>}
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <Boton type="submit" disabled={!listo || guardando}>{guardando ? 'Guardando...' : 'Guardar banner'}</Boton>
          <Boton type="button" variante="contorno" onClick={alCerrar}>Cancelar</Boton>
        </div>
      </Formulario>
    </Modal>
  );
}
