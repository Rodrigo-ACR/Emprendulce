import { useEffect, useState } from 'react';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useSesion } from '../../hooks/useSesion.jsx';
import Avatar from '../../components/Avatar/Avatar.jsx';
import { cambiarAvatar, misDatos, guardarMisDatos, misDireccionesGuardadas, agregarDireccion, editarDireccion,
  direccionPrincipal, borrarDireccion } from '../../services/usuarios.js';
import { validarRut, formatearRut } from '../../utils/rut.js';
import { COMUNAS } from '../../utils/comunas.js';

/*
 * Pestaña "Mis datos" de Mi cuenta.
 * - Datos personales: nombre, RUT y celular se pueden cambiar; el correo es el de inicio de sesión (solo se muestra).
 * - Mis direcciones: tarjetas con la principal primero; se agregan, editan, borran y se elige la principal.
 * La web revisa antes de mandar (para avisar al tiro), pero el que manda es el servidor: revisa todo de nuevo.
 */
const Caja = styled.div`
  display: grid;
  gap: var(--esp-4);

  .seccion { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-3); }
  .seccion h2 { font-size: var(--tam-l); margin: 0; }
  .cabeza { display: flex; justify-content: space-between; align-items: center; gap: var(--esp-3); flex-wrap: wrap; }
  .sub { color: var(--color-texto-suave); font-size: var(--tam-s); margin: 0; }

  .campos { display: grid; grid-template-columns: 1fr 1fr; gap: var(--esp-3); }
  .acciones { display: flex; gap: var(--esp-2); flex-wrap: wrap; align-items: center; }
  .aviso { margin: 0; font-weight: 600; font-size: var(--tam-s); }
  .aviso.ok { color: var(--color-exito); }
  .aviso.error { color: var(--color-error); }

  /* Elegir el avatar: grilla de círculos; el elegido queda con borde rosado */
  .avatares { display: grid; grid-template-columns: repeat(auto-fill, minmax(56px, 1fr)); gap: var(--esp-2); }
  .avatares button { border: 3px solid transparent; border-radius: 50%; padding: 2px; background: none; cursor: pointer; display: grid; place-items: center; }
  .avatares button[aria-checked='true'] { border-color: var(--color-primario); }
  .avatares button:hover { border-color: var(--color-borde); }
  .avatares button[aria-checked='true']:hover { border-color: var(--color-primario); }
  .avatares button:focus-visible { outline: 2px solid var(--color-primario); outline-offset: 2px; }
  .actual { display: flex; align-items: center; gap: var(--esp-3); }

  .direcciones { display: grid; grid-template-columns: repeat(auto-fill, minmax(250px, 1fr)); gap: var(--esp-3); }
  .direccion { border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-3); display: grid; gap: 6px; align-content: start; }
  .direccion.principal { border: 2px solid var(--color-primario); }
  .direccion .titulo { display: flex; align-items: center; gap: var(--esp-2); justify-content: space-between; }
  .direccion strong { font-family: var(--fuente-botones); }
  .direccion p { margin: 0; font-size: var(--tam-s); }
  .direccion .ref { color: var(--color-texto-suave); }
  .direccion .botones { display: flex; gap: var(--esp-3); flex-wrap: wrap; margin-top: 4px; }
  .enlace { background: none; border: none; padding: 0; color: var(--color-primario); font-weight: 600; font-size: var(--tam-s); cursor: pointer; }
  .enlace.peligro { color: var(--color-error); }

  @media (max-width: 640px) { .campos { grid-template-columns: 1fr; } }
`;

// Campo con su etiqueta, ayuda opcional y error (accesible: el error queda unido al campo)
const Etiqueta = styled.label`
  display: grid;
  gap: 4px;
  align-content: start;   /* que todos los campos de una fila partan a la misma altura */
  font-weight: 600;
  font-size: var(--tam-s);
  input, select {
    height: 44px; border: 1.5px solid var(--color-borde); border-radius: 12px; padding: 0 12px;
    background: var(--color-fondo); font-weight: 400; font-size: var(--tam-m); width: 100%;
  }
  input:read-only { color: var(--color-texto-suave); background: var(--color-blanco); }
  input[aria-invalid='true'] { border-color: var(--color-error); }
  small { font-weight: 400; color: var(--color-texto-suave); }
  .error { color: var(--color-error); font-weight: 600; }
`;

function Campo({ id, etiqueta, ayuda, error, ...props }) {
  return (
    <Etiqueta htmlFor={id}>
      {etiqueta}
      <input id={id} aria-invalid={error ? 'true' : undefined} aria-describedby={error || ayuda ? `${id}-nota` : undefined} {...props} />
      {(error || ayuda) && <small id={`${id}-nota`} className={error ? 'error' : ''}>{error || ayuda}</small>}
    </Etiqueta>
  );
}

/** "+56987654321" -> "+56 9 8765 4321" (solo para mostrar; el servidor lo guarda junto). */
function formatearCelular(c) {
  const m = /^\+569(\d{4})(\d{4})$/.exec(c || '');
  return m ? `+56 9 ${m[1]} ${m[2]}` : (c || '');
}

// Los avatares que se pueden elegir (los mismos que acepta el servidor). El de "admin" solo lo ve el admin.
const AVATARES = [...Array.from({ length: 20 }, (_, i) => `usuario-${String(i + 1).padStart(2, '0')}`),
  'chef-mujer', 'chef-hombre', 'alien', 'robot', 'heisenberg'];

const VACIA = { alias: 'Casa', calle: '', numero: '', depto: '', comuna: '', referencia: '', principal: false };

export default function MisDatos() {
  const { usuario, actualizarUsuario } = useSesion();
  const [avisoAvatar, setAvisoAvatar] = useState(null);
  const [datos, setDatos] = useState(null);         // lo guardado en el servidor
  const [form, setForm] = useState(null);           // lo que se está escribiendo
  const [direcciones, setDirecciones] = useState(null);
  const [error, setError] = useState(false);
  const [guardando, setGuardando] = useState(false);
  const [aviso, setAviso] = useState(null);
  const [editando, setEditando] = useState(null);   // dirección abierta en la ventana (VACIA para una nueva)
  const [borrando, setBorrando] = useState(null);   // dirección que se va a borrar (pide confirmar)

  // 1. Esta parte carga los datos y las direcciones al abrir la pestaña
  const cargar = async () => {
    setError(false);
    try {
      const [d, dirs] = await Promise.all([misDatos(), misDireccionesGuardadas()]);
      setDatos(d);
      setForm({ nombre: d.nombre || '', rut: d.rut ? formatearRut(d.rut) : '', celular: formatearCelular(d.celular) });
      setDirecciones(dirs);
    } catch {
      setError(true);
    }
  };
  useEffect(() => { cargar(); }, []);

  if (error) return <Estado texto="No pudimos cargar tus datos." alReintentar={cargar} />;
  if (!datos || !direcciones) return <Cargando texto="Buscando tus datos..." />;

  // 2. Revisión en la web (el servidor revisa de nuevo)
  const errores = {
    nombre: form.nombre.trim().length < 2 ? 'Escribe tu nombre.' : null,
    rut: form.rut.trim() && !validarRut(form.rut) ? 'El RUT no es válido. Revisa el dígito verificador.' : null,
    celular: form.celular.trim() && !/^(\+?56)?\s?9\s?\d{4}\s?\d{4}$/.test(form.celular.trim()) ? 'Usa un celular chileno, por ejemplo +56 9 1234 5678.' : null,
  };
  const hayErrores = Object.values(errores).some(Boolean);
  const cambio = form.nombre.trim() !== (datos.nombre || '') || form.rut.replace(/[^0-9kK]/g, '').toUpperCase() !== (datos.rut || '').replace('-', '')
    || form.celular.replace(/\s/g, '') !== (datos.celular || '');

  // 3. Guardar los datos personales
  const guardar = async (e) => {
    e.preventDefault();
    if (hayErrores) return;
    setGuardando(true); setAviso(null);
    try {
      const d = await guardarMisDatos({ nombre: form.nombre, rut: form.rut, celular: form.celular });
      setDatos(d);
      setForm({ nombre: d.nombre, rut: d.rut ? formatearRut(d.rut) : '', celular: formatearCelular(d.celular) });
      actualizarUsuario({ nombre: d.nombre });    // así el "Hola, ..." de arriba cambia al tiro
      setAviso({ tipo: 'ok', texto: 'Tus datos quedaron guardados.' });
    } catch (err) {
      setAviso({ tipo: 'error', texto: err.message });
    } finally {
      setGuardando(false);
    }
  };

  // 3b. Elegir el avatar: se guarda al tiro y el menú de arriba cambia también
  const elegirAvatar = async (nombre) => {
    setAvisoAvatar(null);
    try {
      const d = await cambiarAvatar(nombre);
      setDatos(d);
      actualizarUsuario({ avatar: { ...(usuario?.avatar || {}), avatar: d.avatar } });
      setAvisoAvatar({ tipo: 'ok', texto: 'Listo, ese es tu nuevo avatar.' });
    } catch (err) {
      setAvisoAvatar({ tipo: 'error', texto: err.message });
    }
  };
  const opciones = datos.rol === 'admin' ? ['admin', ...AVATARES] : AVATARES;

  // 4. Direcciones: después de cada cambio se vuelve a pedir la lista (así la principal queda siempre bien)
  const recargarDirecciones = async () => setDirecciones(await misDireccionesGuardadas());
  const hacerPrincipal = async (d) => {
    try { await direccionPrincipal(d.id); await recargarDirecciones(); } catch (err) { setAviso({ tipo: 'error', texto: err.message }); }
  };
  const confirmarBorrar = async () => {
    const d = borrando;
    setBorrando(null);
    try { await borrarDireccion(d.id); await recargarDirecciones(); } catch (err) { setAviso({ tipo: 'error', texto: err.message }); }
  };

  return (
    <Caja>
      {/* ---------- Avatar (el ícono del perfil) ---------- */}
      <section className="seccion" aria-labelledby="t-avatar">
        <div className="actual">
          <Avatar nombre={datos.avatar} tam={64} />
          <div>
            <h2 id="t-avatar">Tu avatar</h2>
            <p className="sub">Sale en el menú de arriba y junto a tus opiniones.</p>
          </div>
        </div>
        <div className="avatares" role="radiogroup" aria-labelledby="t-avatar">
          {opciones.map((a) => (
            <button key={a} type="button" role="radio" aria-checked={datos.avatar === a} aria-label={`Avatar ${a.replace('-', ' ')}`}
                    onClick={() => elegirAvatar(a)}>
              <Avatar nombre={a} tam={48} />
            </button>
          ))}
        </div>
        {avisoAvatar && <p role="status" className={`aviso ${avisoAvatar.tipo}`}>{avisoAvatar.texto}</p>}
      </section>

      {/* ---------- Datos personales ---------- */}
      <form className="seccion" onSubmit={guardar} noValidate aria-labelledby="t-personales">
        <h2 id="t-personales">Datos personales</h2>
        <div className="campos">
          <Campo id="dato-nombre" etiqueta="Nombre completo" value={form.nombre} maxLength={80} autoComplete="name"
                 onChange={(e) => setForm({ ...form, nombre: e.target.value })} error={errores.nombre} />
          <Campo id="dato-correo" etiqueta="Correo" value={datos.correo} readOnly
                 ayuda="Es el correo con el que inicias sesión, por eso no se cambia aquí." />
          <Campo id="dato-rut" etiqueta="RUT (opcional)" value={form.rut} maxLength={12} placeholder="12.345.678-9" inputMode="text"
                 onChange={(e) => setForm({ ...form, rut: e.target.value })}
                 onBlur={() => form.rut && validarRut(form.rut) && setForm({ ...form, rut: formatearRut(form.rut) })}
                 error={errores.rut} ayuda="Lo usamos para tus boletas." />
          <Campo id="dato-celular" etiqueta="Celular (opcional)" value={form.celular} maxLength={16} placeholder="+56 9 1234 5678"
                 inputMode="tel" autoComplete="tel" onChange={(e) => setForm({ ...form, celular: e.target.value })}
                 error={errores.celular} ayuda="Para que la pastelería te avise de tu pedido." />
        </div>
        <div className="acciones">
          <Boton type="submit" disabled={guardando || hayErrores || !cambio}>{guardando ? 'Guardando...' : 'Guardar cambios'}</Boton>
          {aviso && <p role="status" className={`aviso ${aviso.tipo}`}>{aviso.texto}</p>}
        </div>
      </form>

      {/* ---------- Mis direcciones ---------- */}
      <section className="seccion" aria-labelledby="t-direcciones">
        <div className="cabeza">
          <div>
            <h2 id="t-direcciones">Mis direcciones</h2>
            <p className="sub">La principal es la que sale primero al pagar. Puedes guardar hasta 5.</p>
          </div>
          <Boton variante="contorno" onClick={() => setEditando(VACIA)} disabled={direcciones.length >= 5}>
            <Icono nombre="ubicacion" tam={18} />Agregar dirección
          </Boton>
        </div>
        {direcciones.length === 0 && <p className="sub">Todavía no tienes direcciones guardadas.</p>}
        <div className="direcciones">
          {direcciones.map((d) => (
            <article key={d.id} className={`direccion${d.principal ? ' principal' : ''}`} aria-label={`Dirección ${d.alias}`}>
              <div className="titulo">
                <strong>{d.alias}</strong>
                {d.principal && <Chip>Principal</Chip>}
              </div>
              <p>{d.calle} {d.numero}{d.depto ? `, ${d.depto}` : ''}</p>
              <p>{d.comuna}, Región Metropolitana</p>
              {d.referencia && <p className="ref">{d.referencia}</p>}
              <div className="botones">
                <button type="button" className="enlace" onClick={() => setEditando({ ...d, depto: d.depto || '', referencia: d.referencia || '' })}>Editar</button>
                {!d.principal && <button type="button" className="enlace" onClick={() => hacerPrincipal(d)}>Hacer principal</button>}
                <button type="button" className="enlace peligro" onClick={() => setBorrando(d)}>Borrar</button>
              </div>
            </article>
          ))}
        </div>
      </section>

      {/* Ventana para agregar o editar una dirección */}
      {editando && (
        <VentanaDireccion inicial={editando} alCerrar={() => setEditando(null)}
          alGuardar={async () => { setEditando(null); await recargarDirecciones(); }} />
      )}

      {/* Confirmación antes de borrar */}
      <Modal abierto={!!borrando} alCerrar={() => setBorrando(null)} titulo="¿Borrar esta dirección?">
        <div style={{ display: 'grid', gap: 12 }}>
          <p style={{ margin: 0 }}>{borrando && `${borrando.alias}: ${borrando.calle} ${borrando.numero}, ${borrando.comuna}.`} Los pedidos que ya hiciste con ella no cambian.</p>
          <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
            <Boton onClick={confirmarBorrar}>Sí, borrar</Boton>
            <Boton variante="contorno" onClick={() => setBorrando(null)}>Cancelar</Boton>
          </div>
        </div>
      </Modal>
    </Caja>
  );
}

/**
 * Ventana con el formulario de una dirección. Si "inicial" trae id, edita; si no, agrega.
 * Calle, número y comuna son obligatorios; la comuna se elige de la lista de la Región Metropolitana.
 */
function VentanaDireccion({ inicial, alCerrar, alGuardar }) {
  const [d, setD] = useState(inicial);
  const [enviando, setEnviando] = useState(false);
  const [problema, setProblema] = useState(null);
  const cambiar = (campo) => (e) => setD({ ...d, [campo]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });
  const completa = d.calle.trim().length >= 2 && d.numero.trim() && d.comuna;

  const enviar = async (e) => {
    e.preventDefault();
    if (!completa) return;
    setEnviando(true); setProblema(null);
    const cuerpo = { alias: d.alias, calle: d.calle, numero: d.numero, depto: d.depto, comuna: d.comuna, referencia: d.referencia, principal: d.principal };
    try {
      if (d.id) await editarDireccion(d.id, cuerpo); else await agregarDireccion(cuerpo);
      await alGuardar();
    } catch (err) {
      setProblema(err.message);
      setEnviando(false);
    }
  };

  return (
    <Modal abierto alCerrar={alCerrar} titulo={d.id ? 'Editar dirección' : 'Nueva dirección'}>
      <form onSubmit={enviar} noValidate style={{ display: 'grid', gap: 12, textAlign: 'left' }}>
        <Etiqueta htmlFor="dir-alias">Nombre de la dirección
          <select id="dir-alias" value={['Casa', 'Trabajo', 'Pareja', 'Familia'].includes(d.alias) ? d.alias : 'Otra'}
                  onChange={(e) => setD({ ...d, alias: e.target.value === 'Otra' ? '' : e.target.value })}>
            {['Casa', 'Trabajo', 'Pareja', 'Familia', 'Otra'].map((a) => <option key={a}>{a}</option>)}
          </select>
        </Etiqueta>
        {!['Casa', 'Trabajo', 'Pareja', 'Familia'].includes(d.alias) && (
          <Campo id="dir-alias-otro" etiqueta="¿Cómo la llamamos?" value={d.alias} maxLength={30} onChange={cambiar('alias')} placeholder="Ej: Donde la abuela" />
        )}
        <Campo id="dir-calle" etiqueta="Calle" value={d.calle} maxLength={100} onChange={cambiar('calle')} autoComplete="address-line1" placeholder="Ej: Av. Concha y Toro" />
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12 }}>
          <Campo id="dir-numero" etiqueta="Número" value={d.numero} maxLength={10} onChange={cambiar('numero')} placeholder="1234 o S/N" />
          <Campo id="dir-depto" etiqueta="Depto u oficina (opcional)" value={d.depto} maxLength={20} onChange={cambiar('depto')} autoComplete="address-line2" />
        </div>
        <Etiqueta htmlFor="dir-comuna">Comuna
          <select id="dir-comuna" value={d.comuna} onChange={cambiar('comuna')}>
            <option value="">Elige tu comuna</option>
            {COMUNAS.map((c) => <option key={c}>{c}</option>)}
          </select>
        </Etiqueta>
        <Campo id="dir-ref" etiqueta="Referencia (opcional)" value={d.referencia} maxLength={160} onChange={cambiar('referencia')} placeholder="Ej: casa con reja verde" />
        <label style={{ display: 'flex', gap: 8, alignItems: 'center', fontSize: 14 }}>
          <input type="checkbox" checked={!!d.principal} onChange={cambiar('principal')} /> Usar como dirección principal
        </label>
        {problema && <p role="alert" style={{ margin: 0, color: 'var(--color-error)', fontWeight: 600 }}>{problema}</p>}
        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
          <Boton type="submit" disabled={!completa || enviando}>{enviando ? 'Guardando...' : 'Guardar dirección'}</Boton>
          <Boton type="button" variante="contorno" onClick={alCerrar}>Cancelar</Boton>
        </div>
      </form>
    </Modal>
  );
}
