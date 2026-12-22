import { useState } from 'react';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Imagen from '../../components/Imagen/Imagen.jsx';
import { prepararFoto } from '../../utils/foto.js';
import { validarRut, formatearRut } from '../../utils/rut.js';
import { postular, subirArchivoPostulacion } from '../../services/postulaciones.js';
import { COMUNAS } from './comunas.js';

const PASOS = ['Tus datos', 'Tu pastelería', 'Productos', 'Documentos', 'Enviar'];
const MAX_PDF = 5 * 1024 * 1024;

const Caja = styled.form`
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-l);
  padding: var(--esp-5);
  display: grid;
  gap: var(--esp-4);
  h2 { font-family: var(--fuente-botones); font-size: var(--tam-l); }
  label { display: grid; gap: 4px; font-size: var(--tam-s); font-weight: 600; }
  input, textarea { border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2) var(--esp-3); background: var(--color-fondo); font-weight: 400; font: inherit; }
  input { height: 44px; }
  input:focus, textarea:focus { outline: none; border-color: var(--color-primario); box-shadow: var(--foco); }
  input[readonly] { color: var(--color-texto-suave); }
  .dos { display: grid; grid-template-columns: 1fr 1fr; gap: var(--esp-3); }
  .ayuda { font-weight: 400; color: var(--color-texto-suave); font-size: var(--tam-xs); }
  .botones { display: flex; justify-content: space-between; gap: var(--esp-3); }
  @media (max-width: 600px) { padding: var(--esp-4); .dos { grid-template-columns: 1fr; } }
`;
const Pasos = styled.ol`
  display: flex;
  gap: var(--esp-2);
  list-style: none;
  padding: 0;
  margin: 0 0 var(--esp-4);
  flex-wrap: wrap;
  li { display: flex; align-items: center; gap: 6px; font-size: var(--tam-s); color: var(--color-texto-suave); }
  li b { width: 26px; height: 26px; border-radius: 50%; display: grid; place-items: center; border: 2px solid var(--color-borde); font-size: 12px; }
  li.actual { color: var(--color-texto); font-weight: 700; }
  li.actual b { border-color: var(--color-primario); background: var(--color-primario); color: var(--color-blanco); }
  li.hecho b { border-color: var(--color-secundario); background: var(--color-secundario); color: var(--color-blanco); }
  li + li::before { content: ''; width: 18px; height: 2px; background: var(--color-borde); margin-right: 4px; }
`;
const Fotos = styled.div`
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(110px, 1fr));
  gap: var(--esp-3);
  .foto { position: relative; aspect-ratio: 1; border-radius: var(--radio-m); overflow: hidden; border: 1px solid var(--color-borde); }
  .foto button { position: absolute; top: 4px; right: 4px; width: 28px; height: 28px; border-radius: 50%; border: none; background: rgba(255,255,255,.9); display: grid; place-items: center; }
  .agregar { aspect-ratio: 1; border: 2px dashed var(--color-borde); border-radius: var(--radio-m); background: var(--color-fondo); display: grid; place-items: center; text-align: center; font-size: var(--tam-xs); color: var(--color-texto-suave); cursor: pointer; padding: 8px; }
  .agregar:hover { border-color: var(--color-primario); }
  input[type='file'] { display: none; }
`;
const Documento = styled.div`
  display: flex;
  gap: var(--esp-3);
  align-items: center;
  flex-wrap: wrap;
  border: 1.5px dashed var(--color-borde);
  border-radius: var(--radio-m);
  padding: var(--esp-3);
  .listo { color: #2F7D5D; font-weight: 600; display: flex; gap: 6px; align-items: center; }
  input[type='file'] { display: none; }
`;
const Resumen = styled.dl`
  display: grid;
  grid-template-columns: 160px 1fr;
  gap: 6px var(--esp-3);
  margin: 0;
  font-size: var(--tam-s);
  dt { color: var(--color-texto-suave); }
  dd { margin: 0; font-weight: 600; overflow-wrap: anywhere; }
  @media (max-width: 520px) { grid-template-columns: 1fr; dd { margin-bottom: 6px; } }
`;

/**
 * Formulario de postulación en 5 pasos.
 * Las fotos y documentos se suben apenas se eligen (quedan privados) y al final se envía todo junto.
 */
export default function Formulario({ usuario, alEnviar }) {
  const [paso, setPaso] = useState(0);
  const [f, setF] = useState({ telefono: '', nombrePasteleria: '', rut: '', direccion: '', comuna: '', descripcion: '' });
  const [fotos, setFotos] = useState([]);              // { ruta, vista }
  const [resolucion, setResolucion] = useState(null);  // { ruta, nombre }
  const [fotoLocal, setFotoLocal] = useState(null);    // { ruta, vista }
  const [acepto, setAcepto] = useState(false);
  const [subiendo, setSubiendo] = useState('');
  const [error, setError] = useState('');
  const [enviando, setEnviando] = useState(false);

  // Cambia un campo y borra el aviso de error
  const poner = (k, v) => { setF({ ...f, [k]: v }); setError(''); };

  // Esta parte revisa el paso actual antes de avanzar (el servidor vuelve a revisar todo)
  const problema = () => {
    if (paso === 0) {
      if (!/^\+?(56)?\s?9[\s\d]{8,10}$/.test(f.telefono.trim())) return 'Escribe un celular chileno, por ejemplo +56 9 1234 5678.';
    }
    if (paso === 1) {
      if (f.nombrePasteleria.trim().length < 3) return 'Escribe el nombre de tu pastelería.';
      if (/[<>]/.test(f.nombrePasteleria)) return 'El nombre no puede tener < ni >.';
      if (!validarRut(f.rut)) return 'El RUT no es válido. Revisa el número y el dígito verificador.';
      if (f.direccion.trim().length < 5) return 'Escribe la dirección de tu pastelería (o desde donde preparas).';
      if (f.comuna.trim().length < 2) return 'Escribe la comuna.';
    }
    if (paso === 2 && fotos.length === 0) return 'Sube al menos una foto de tus productos.';
    if (paso === 3 && !resolucion) return 'Sube tu resolución sanitaria (PDF o foto).';
    if (paso === 4 && !acepto) return 'Marca la casilla para enviar tu postulación.';
    return '';
  };

  const siguiente = () => {
    const p = problema();
    if (p) { setError(p); return; }
    setError('');
    setPaso(paso + 1);
  };

  // Esta parte prepara una foto (webp, más chica, sin datos de la cámara) y la sube a la carpeta privada
  const subirFoto = async (archivo, tipo) => {
    const webp = await prepararFoto(archivo);
    const { ruta } = await subirArchivoPostulacion(tipo, webp);
    return { ruta, vista: URL.createObjectURL(webp) };
  };

  // Fotos de productos (hasta 5)
  const elegirFotos = async (e) => {
    const archivos = [...e.target.files].slice(0, 5 - fotos.length);
    e.target.value = '';
    setError('');
    for (const a of archivos) {
      setSubiendo('fotos');
      try {
        const nueva = await subirFoto(a, 'producto');
        setFotos((fs) => [...fs, nueva]);
      } catch (err) { setError(err.message); }
    }
    setSubiendo('');
  };

  // Resolución sanitaria: un PDF tal cual (máximo 5 MB) o una foto del documento
  const elegirResolucion = async (e) => {
    const a = e.target.files?.[0];
    e.target.value = '';
    if (!a) return;
    setError(''); setSubiendo('resolucion');
    try {
      if (a.type === 'application/pdf') {
        if (a.size > MAX_PDF) throw new Error('El PDF pesa más de 5 MB.');
        const { ruta } = await subirArchivoPostulacion('resolucion', a);
        setResolucion({ ruta, nombre: a.name });
      } else {
        const { ruta } = await subirFoto(a, 'resolucion');
        setResolucion({ ruta, nombre: a.name });
      }
    } catch (err) { setError(err.message); }
    setSubiendo('');
  };

  // Foto de la dueña en su local (opcional, sirve para el sello de verificada)
  const elegirLocal = async (e) => {
    const a = e.target.files?.[0];
    e.target.value = '';
    if (!a) return;
    setError(''); setSubiendo('local');
    try { setFotoLocal(await subirFoto(a, 'local')); } catch (err) { setError(err.message); }
    setSubiendo('');
  };

  // Envía la postulación con las rutas de los archivos ya subidos
  const enviar = async (e) => {
    e.preventDefault();
    if (paso < 4) { siguiente(); return; }
    const p = problema();
    if (p) { setError(p); return; }
    setEnviando(true); setError('');
    try {
      const r = await postular({
        ...f, rut: formatearRut(f.rut), descripcion: f.descripcion.trim() || null,
        fotos: fotos.map((x) => x.ruta), resolucion: resolucion.ruta, fotoLocal: fotoLocal?.ruta || null,
      });
      alEnviar(r.numero);
    } catch (err) {
      setError(err.message);
      setEnviando(false);
    }
  };

  return (
    <div>
      <Pasos aria-label="Pasos de la postulación">
        {PASOS.map((n, i) => (
          <li key={n} className={i < paso ? 'hecho' : i === paso ? 'actual' : ''} aria-current={i === paso ? 'step' : undefined}>
            <b>{i < paso ? <Icono nombre="check" tam={14} /> : i + 1}</b>{n}
          </li>
        ))}
      </Pasos>

      <Caja onSubmit={enviar} noValidate>
        {paso === 0 && (
          <>
            <h2>Tus datos</h2>
            <div className="dos">
              <label>Nombre<input value={usuario.nombre} readOnly /></label>
              <label>Correo<input value={usuario.correo || ''} readOnly /></label>
            </div>
            <label>Celular
              <input value={f.telefono} onChange={(e) => poner('telefono', e.target.value)} placeholder="+56 9 1234 5678" autoComplete="tel" inputMode="tel" maxLength={16} />
              <span className="ayuda">Solo lo ve el equipo de Emprendulce, para contactarte por tu postulación.</span>
            </label>
          </>
        )}

        {paso === 1 && (
          <>
            <h2>Tu pastelería</h2>
            <label>Nombre de la pastelería<input value={f.nombrePasteleria} onChange={(e) => poner('nombrePasteleria', e.target.value)} maxLength={80} placeholder="Ej: Dulzura Andina" /></label>
            <label>RUT (tuyo o de tu empresa)
              <input value={f.rut} onChange={(e) => poner('rut', e.target.value)} onBlur={() => f.rut && poner('rut', formatearRut(f.rut))} maxLength={12} placeholder="12.345.678-5" />
            </label>
            <div className="dos">
              <label>Dirección<input value={f.direccion} onChange={(e) => poner('direccion', e.target.value)} maxLength={160} placeholder="Av. Pajaritos 2500" autoComplete="street-address" /></label>
              <label>Comuna
                <input value={f.comuna} onChange={(e) => poner('comuna', e.target.value)} list="lista-comunas" maxLength={50} placeholder="Maipú" />
                <datalist id="lista-comunas">{COMUNAS.map((c) => <option key={c} value={c} />)}</datalist>
              </label>
            </div>
            <label>¿Qué haces mejor? (opcional)
              <textarea rows={4} value={f.descripcion} onChange={(e) => poner('descripcion', e.target.value)} maxLength={1000}
                placeholder="Tortas de tres leches y kuchenes de temporada." />
              <span className="ayuda">Si te aprueban, esto aparece como la historia de tu tienda (la puedes cambiar después).</span>
            </label>
          </>
        )}

        {paso === 2 && (
          <>
            <h2>Tus productos</h2>
            <p style={{ margin: 0 }}>Sube entre 1 y 5 fotos de lo que preparas. Las convertimos a .webp y les quitamos los datos de la cámara.</p>
            <Fotos>
              {fotos.map((x, i) => (
                <div className="foto" key={x.ruta}>
                  <Imagen src={x.vista} alt={`Producto ${i + 1}`} />
                  <button type="button" aria-label={`Quitar foto ${i + 1}`} onClick={() => setFotos(fotos.filter((_, j) => j !== i))}><Icono nombre="eliminar" tam={16} /></button>
                </div>
              ))}
              {fotos.length < 5 && (
                <label className="agregar">
                  <input type="file" accept="image/*" multiple onChange={elegirFotos} disabled={!!subiendo} />
                  {subiendo === 'fotos' ? 'Subiendo...' : <span><Icono nombre="foto" tam={28} /><br />Agregar fotos</span>}
                </label>
              )}
            </Fotos>
          </>
        )}

        {paso === 3 && (
          <>
            <h2>Documentos y verificación</h2>
            <b style={{ fontSize: 14 }}>Resolución sanitaria (PDF o foto, obligatoria)</b>
            <Documento>
              {resolucion ? <span className="listo"><Icono nombre="check" tam={18} />{resolucion.nombre}</span> : <span className="ayuda">Todavía no la subes.</span>}
              <label style={{ marginLeft: 'auto' }}>
                <input type="file" accept="application/pdf,image/*" onChange={elegirResolucion} disabled={!!subiendo} />
                <Boton as="span" variante="contorno">{subiendo === 'resolucion' ? 'Subiendo...' : resolucion ? 'Cambiar' : 'Subir documento'}</Boton>
              </label>
            </Documento>
            <b style={{ fontSize: 14 }}>Foto tuya en tu local (opcional, para el sello de verificada)</b>
            <Documento>
              {fotoLocal ? <span style={{ width: 72, height: 72, borderRadius: 12, overflow: 'hidden' }}><Imagen src={fotoLocal.vista} alt="Tu foto en el local" /></span>
                : <span className="ayuda">Opcional.</span>}
              <label style={{ marginLeft: 'auto' }}>
                <input type="file" accept="image/*" onChange={elegirLocal} disabled={!!subiendo} />
                <Boton as="span" variante="contorno">{subiendo === 'local' ? 'Subiendo...' : fotoLocal ? 'Cambiar' : 'Subir foto'}</Boton>
              </label>
            </Documento>
            <span className="ayuda">Estos archivos son privados: solo los ve el equipo de Emprendulce para revisar tu postulación.</span>
          </>
        )}

        {paso === 4 && (
          <>
            <h2>Revisa y envía</h2>
            <Resumen>
              <dt>Pastelería</dt><dd>{f.nombrePasteleria}</dd>
              <dt>RUT</dt><dd>{formatearRut(f.rut)}</dd>
              <dt>Dirección</dt><dd>{f.direccion}, {f.comuna}</dd>
              <dt>Celular</dt><dd>{f.telefono}</dd>
              <dt>Fotos</dt><dd>{fotos.length} foto(s) de productos</dd>
              <dt>Documentos</dt><dd>Resolución sanitaria{fotoLocal ? ' y foto en el local' : ''}</dd>
            </Resumen>
            <label style={{ display: 'flex', gap: 8, alignItems: 'flex-start', fontWeight: 400 }}>
              <input type="checkbox" checked={acepto} onChange={(e) => { setAcepto(e.target.checked); setError(''); }} style={{ height: 'auto', marginTop: 4, accentColor: 'var(--color-primario)' }} />
              Confirmo que los datos son reales y acepto que Emprendulce cobra una comisión del 10 % por cada venta.
            </label>
          </>
        )}

        {error && <p role="alert" style={{ margin: 0, color: 'var(--color-error)', fontWeight: 600 }}>{error}</p>}
        <div className="botones">
          <Boton type="button" variante="texto" onClick={() => { setError(''); setPaso(paso - 1); }} style={{ visibility: paso ? 'visible' : 'hidden' }}>Anterior</Boton>
          <Boton type="submit" disabled={enviando || !!subiendo}>{paso < 4 ? 'Siguiente' : enviando ? 'Enviando...' : 'Enviar postulación'}</Boton>
        </div>
      </Caja>
    </div>
  );
}
