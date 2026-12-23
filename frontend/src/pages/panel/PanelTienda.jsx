import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import SubirFoto from '../../components/SubirFoto/SubirFoto.jsx';
import Verificado from '../../components/Verificado/Verificado.jsx';
import { leerMiTienda, guardarMiTienda, agregarDiaCerrado, borrarDiaCerrado } from '../../services/catalogo.js';
import { ahoraEnChile, fechaCorta } from '../../utils/disponibilidad.js';
import { subirFotoPasteleria, quitarFotoPasteleria } from '../../services/archivos.js';
import { TEMAS } from '../../styles/temas.js';

const Marco = styled.form`
  display: grid;
  gap: var(--esp-4);
  max-width: 820px;
  h1 { font-size: var(--tam-xl); }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-3); }
  .caja h2 { font-family: var(--fuente-botones); font-size: var(--tam-l); }
  .caja > small, .nota { color: var(--color-texto-suave); font-size: var(--tam-xs); }
  label { display: grid; gap: 4px; font-size: var(--tam-s); font-weight: 600; }
  input, select, textarea { border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2) var(--esp-3); background: var(--color-fondo); font-weight: 400; }
  input, select { height: 44px; }
  /* En celular nada se sale de la caja: los campos se achican hasta su espacio */
  .caja, label { min-width: 0; }
  input, select, textarea { width: 100%; min-width: 0; box-sizing: border-box; }
  .dia input, .interruptor input { width: auto; }
  input:focus, select:focus, textarea:focus { outline: none; border-color: var(--color-primario); box-shadow: var(--foco); }
  .dos { display: grid; grid-template-columns: 1fr 1fr; gap: var(--esp-4); }
  .datos { display: grid; grid-template-columns: 140px 1fr; gap: 6px var(--esp-3); font-size: var(--tam-s); }
  .datos dt { color: var(--color-texto-suave); }
  .datos dd { margin: 0; font-weight: 600; }
  .contador { justify-self: end; font-size: var(--tam-xs); color: var(--color-texto-suave); font-weight: 400; }
  .fila { display: flex; gap: var(--esp-2); align-items: center; flex-wrap: wrap; }
  .enlace { background: none; border: none; padding: 0; color: var(--color-primario); font-weight: 600; font-size: var(--tam-s); cursor: pointer; justify-self: start; }
  .enlace.peligro { color: var(--color-error); }
  /* Interruptor para pausar la tienda */
  .interruptor { display: flex; align-items: center; justify-content: space-between; gap: var(--esp-3); font-weight: 600; }
  .interruptor input { appearance: none; width: 48px; height: 28px; border-radius: 999px; background: var(--color-borde); position: relative; cursor: pointer; border: none; padding: 0; flex: none; transition: background .2s; }
  .interruptor input::after { content: ''; position: absolute; top: 3px; left: 3px; width: 22px; height: 22px; border-radius: 50%; background: #fff; box-shadow: 0 1px 3px rgba(0,0,0,.2); transition: left .2s; }
  .interruptor input:checked { background: var(--color-error); }
  .interruptor input:checked::after { left: 23px; }
  .interruptor input:focus-visible { box-shadow: var(--foco); }
  .pausa { background: #FFF4D6; border: 1px solid #E8C15A; border-radius: var(--radio-m); padding: var(--esp-3); font-size: var(--tam-s); margin: 0; }
  /* Días cerrados */
  .cerrados { display: grid; gap: var(--esp-2); }
  .cerrado-item { display: flex; justify-content: space-between; align-items: center; gap: var(--esp-3); border: 1px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2) var(--esp-3); font-size: var(--tam-s); }
  .cerrado-item b { font-family: var(--fuente-botones); }
  .nuevo-cerrado { display: grid; grid-template-columns: 1fr 1fr 1.4fr auto; gap: var(--esp-3); align-items: end; }
  @media (max-width: 640px) { .dos { grid-template-columns: 1fr; } .nuevo-cerrado { grid-template-columns: 1fr 1fr; } }
`;
const Horario = styled.div`
  display: grid;
  grid-template-columns: 130px 1fr 1fr;
  gap: var(--esp-3);
  align-items: center;
  .dia { display: flex; flex-direction: row; align-items: center; gap: var(--esp-2); font-weight: 600; }
  .dia input { height: auto; accent-color: var(--color-primario); }
  input[type='time'] { width: 100%; }
  .cerrado { grid-column: 2 / 4; color: var(--color-texto-suave); font-size: var(--tam-s); }
  @media (max-width: 520px) { grid-template-columns: 1fr 1fr; .dia { grid-column: 1 / 3; } .cerrado { grid-column: 1 / 3; } }
`;
const Temas = styled.div`
  display: flex;
  gap: var(--esp-3);
  flex-wrap: wrap;
  button { flex: 1; min-width: 180px; border: 2px solid var(--color-borde); border-radius: var(--radio-m); background: var(--color-blanco); padding: var(--esp-3); display: grid; gap: var(--esp-2); justify-items: start; font-weight: 600; }
  button[aria-pressed='true'] { border-color: var(--color-primario); background: #fff5f7; }
  .muestras { display: flex; gap: 4px; }
  .muestras i { width: 28px; height: 28px; border-radius: 50%; border: 1px solid rgba(0, 0, 0, 0.1); }
`;
const Barra = styled.div`
  position: sticky;
  bottom: 0;
  background: var(--color-fondo);
  padding: var(--esp-3) 0;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: var(--esp-3);
  flex-wrap: wrap;
  border-top: 1px solid var(--color-borde);
`;

// Días en el orden en que se muestran (la base guarda 0 = domingo ... 6 = sábado)
const DIAS = [[1, 'Lunes'], [2, 'Martes'], [3, 'Miércoles'], [4, 'Jueves'], [5, 'Viernes'], [6, 'Sábado'], [0, 'Domingo']];
// Hasta dónde puede despachar (0 = solo retiro)
const RADIOS = [[0, 'Solo retiro en el local'], [3, 'Hasta 3 km'], [5, 'Hasta 5 km'], [8, 'Hasta 8 km'], [10, 'Hasta 10 km']];

// Texto de un período cerrado: "20 ene" o "del 20 ene al 27 ene"
const rango = (c) => (c.desde === c.hasta ? `El ${fechaCorta(c.desde)}` : `Del ${fechaCorta(c.desde)} al ${fechaCorta(c.hasta)}`);
// WhatsApp guardado (+56912345678) a como se escribe (+56 9 1234 5678)
const verWhatsapp = (w) => { const m = /^\+569(\d{4})(\d{4})$/.exec(w || ''); return m ? `+56 9 ${m[1]} ${m[2]}` : (w || ''); };

// Pasa los horarios de la base a una fila por día (abierto o cerrado), para el formulario
function aFilas(horarios) {
  return Object.fromEntries(DIAS.map(([d]) => {
    const h = horarios.find((x) => x.dia === d);
    return [d, h ? { abierto: true, abre: h.abre, cierra: h.cierra } : { abierto: false, abre: '10:00', cierra: '19:00' }];
  }));
}

export default function PanelTienda() {
  const [t, setT] = useState(null);           // la tienda como está guardada
  const [f, setF] = useState(null);           // el formulario
  const [error, setError] = useState('');
  const [cargando, setCargando] = useState(true);
  const [guardando, setGuardando] = useState(false);
  const [estado, setEstado] = useState('guardado');   // 'guardado' o 'cambios'
  const [nuevoCerrado, setNuevoCerrado] = useState({ desde: '', hasta: '', motivo: '' });   // formulario de días cerrados
  const [avisoCerrado, setAvisoCerrado] = useState(null);
  const [agregando, setAgregando] = useState(false);

  // Esta parte carga la tienda al abrir la página
  useEffect(() => {
    leerMiTienda()
      .then((d) => {
        setT(d);
        setF({ historia: d.historia || '', tema: d.tema, radio: d.radioDespachoKm, costo: d.costoDespacho, horarios: aFilas(d.horarios),
          instagram: d.instagram || '', whatsapp: verWhatsapp(d.whatsapp), pausada: !!d.pausada, mensajePausa: d.mensajePausa || '' });
      })
      .catch((e) => setError(e.message))
      .finally(() => setCargando(false));
  }, []);

  // Si hay cambios sin guardar y se intenta cerrar la pestaña, el navegador pregunta antes
  useEffect(() => {
    if (estado !== 'cambios') return undefined;
    const avisar = (e) => { e.preventDefault(); e.returnValue = ''; };
    window.addEventListener('beforeunload', avisar);
    return () => window.removeEventListener('beforeunload', avisar);
  }, [estado]);

  if (cargando) return <Cargando />;
  if (!f) return <Estado texto={error || 'No pudimos cargar tu tienda.'} />;

  // Cambia un campo y marca que hay cambios sin guardar
  const poner = (k, v) => { setF({ ...f, [k]: v }); setEstado('cambios'); setError(''); };
  // Cambia un dato de un día (abierto, abre o cierra)
  const ponerDia = (d, k, v) => poner('horarios', { ...f.horarios, [d]: { ...f.horarios[d], [k]: v } });

  // Copia el horario del lunes a todos los días que están abiertos (para no escribirlo 6 veces)
  const copiarLunes = () => {
    const l = f.horarios[1];
    poner('horarios', Object.fromEntries(DIAS.map(([d]) => [d, f.horarios[d].abierto ? { ...f.horarios[d], abre: l.abre, cierra: l.cierra } : f.horarios[d]])));
  };

  // Días cerrados: se guardan al tiro (no esperan el botón de abajo)
  const hoy = ahoraEnChile().fecha;
  const agregarCerrado = async () => {
    setAvisoCerrado(null);
    const { desde, hasta, motivo } = nuevoCerrado;
    // Revisión rápida en la web (el servidor revisa de nuevo)
    if (!desde) { setAvisoCerrado('Elige desde qué día.'); return; }
    const fin = hasta || desde;   // sin fecha de término: es un solo día
    if (fin < desde) { setAvisoCerrado('La fecha de término debe ser igual o después de la de inicio.'); return; }
    setAgregando(true);
    try {
      const d = await agregarDiaCerrado({ desde, hasta: fin, motivo: motivo.trim() || null });
      setT(d);
      setNuevoCerrado({ desde: '', hasta: '', motivo: '' });
    } catch (err) {
      setAvisoCerrado(err.message);
    } finally {
      setAgregando(false);
    }
  };
  const quitarCerrado = async (c) => {
    setAvisoCerrado(null);
    try { setT(await borrarDiaCerrado(c.id)); } catch (err) { setAvisoCerrado(err.message); }
  };

  // Revisión rápida antes de enviar (el servidor vuelve a revisar todo)
  const malDia = DIAS.find(([d]) => f.horarios[d].abierto && f.horarios[d].cierra <= f.horarios[d].abre);
  const problema = malDia ? `El ${malDia[1].toLowerCase()} la hora de cierre debe ser después de la de apertura.`
    : (f.costo === '' || Number(f.costo) < 0 || Number(f.costo) > 20000) ? 'El despacho puede costar entre $0 y $20.000.'
    : (f.instagram.trim() && !/^@?[A-Za-z0-9._]{1,30}$/.test(f.instagram.trim().replace(/^(https?:\/\/)?(www\.)?instagram\.com\//, '').replace(/\/+$/, ''))) ? 'El Instagram solo puede tener letras, números, puntos y guiones bajos.'
    : (f.whatsapp.trim() && !/^(\+?56)?9\d{8}$/.test(f.whatsapp.replace(/[\s\-()]/g, ''))) ? 'Usa un WhatsApp chileno, por ejemplo +56 9 1234 5678.' : '';

  // Esta parte guarda: arma los horarios solo con los días abiertos y envía todo junto
  const guardar = async (e) => {
    e.preventDefault();
    if (problema) { setError(problema); return; }
    setGuardando(true); setError('');
    try {
      const d = await guardarMiTienda({
        historia: f.historia.trim() || null,
        tema: f.tema,
        radioDespachoKm: Number(f.radio),
        costoDespacho: Number(f.costo),
        horarios: DIAS.filter(([dia]) => f.horarios[dia].abierto).map(([dia]) => ({ dia, abre: f.horarios[dia].abre, cierra: f.horarios[dia].cierra })),
        instagram: f.instagram.trim() || null,
        whatsapp: f.whatsapp.trim() || null,
        pausada: f.pausada,
        mensajePausa: f.mensajePausa.trim() || null,
      });
      setT(d);
      setF((x) => ({ ...x, instagram: d.instagram || '', whatsapp: verWhatsapp(d.whatsapp) }));   // como quedó guardado
      setEstado('guardado');
    } catch (err) {
      setError(err.message);
    } finally {
      setGuardando(false);
    }
  };

  return (
    <Marco onSubmit={guardar} noValidate>
      <h1>Mi tienda</h1>

      {/* Datos que se revisaron al aprobar la postulación: solo se muestran */}
      <div className="caja">
        <h2>Datos de la tienda</h2>
        <dl className="datos">
          <dt>Nombre</dt><dd style={{ display: 'flex', gap: 8, alignItems: 'center' }}>{t.nombre} {t.verificada && <Verificado />}</dd>
          <dt>Dirección</dt><dd>{t.direccion}, {t.comuna}</dd>
          <dt>Tu página</dt><dd><Link to={`/p/${t.slug}`} style={{ color: 'var(--color-primario)' }}>emprendulce.cl/p/{t.slug}</Link></dd>
        </dl>
        <small>El nombre y la dirección se revisaron al aprobar tu postulación. Para cambiarlos, escríbenos a soporte.</small>
      </div>

      {/* Fotos: se suben al tiro, no esperan al botón Guardar */}
      <div className="caja">
        <h2>Fotos</h2>
        <div className="dos">
          <div style={{ display: 'grid', gap: 8 }}>
            <b>La chef</b>
            <SubirFoto actual={t.fotoChef} icono={{ carpeta: 'svg-avatares', nombre: 'chef-mujer' }} texto="Foto de la chef"
              alElegir={(webp) => subirFotoPasteleria('chef', webp)} alQuitar={() => quitarFotoPasteleria('chef')} />
          </div>
          <div style={{ display: 'grid', gap: 8 }}>
            <b>El local</b>
            <SubirFoto actual={t.fotoLocal} icono={{ nombre: 'tienda' }} texto="Foto del local"
              alElegir={(webp) => subirFotoPasteleria('local', webp)} alQuitar={() => quitarFotoPasteleria('local')} />
          </div>
        </div>
      </div>

      {/* Pausar: para cuando no puede atender (enfermedad, mucha demanda...). Se guarda con el botón de abajo */}
      <div className="caja">
        <h2>Recibir pedidos</h2>
        <label className="interruptor">
          <span>Pausar mi tienda<br /><small style={{ fontWeight: 400, color: 'var(--color-texto-suave)' }}>Tus productos se siguen viendo, pero nadie puede pedir hasta que la vuelvas a abrir.</small></span>
          <input type="checkbox" role="switch" checked={f.pausada} onChange={(e) => poner('pausada', e.target.checked)} aria-label="Pausar mi tienda" />
        </label>
        {f.pausada && (
          <>
            <p className="pausa">Tu tienda quedará pausada al guardar. Los pedidos que ya tienes siguen igual.</p>
            <label>Mensaje para tus clientas (opcional)
              <input value={f.mensajePausa} maxLength={120} onChange={(e) => poner('mensajePausa', e.target.value)} placeholder="Ej: Volvemos el lunes con todo" />
              <span className="contador">{f.mensajePausa.length}/120</span>
            </label>
          </>
        )}
      </div>

      <div className="caja">
        <h2>Contacto</h2>
        <small>Opcional. Sale en tu página para que te encuentren y te escriban.</small>
        <div className="dos">
          <label>Instagram
            <input value={f.instagram} maxLength={100} onChange={(e) => poner('instagram', e.target.value)} placeholder="@tu.pasteleria" autoComplete="off" />
          </label>
          <label>WhatsApp
            <input type="tel" value={f.whatsapp} maxLength={20} onChange={(e) => poner('whatsapp', e.target.value)} placeholder="+56 9 1234 5678" autoComplete="tel" />
          </label>
        </div>
      </div>

      <div className="caja">
        <h2>Nuestra historia</h2>
        <label>Cuéntale a tus clientas cómo empezó todo
          <textarea rows={6} value={f.historia} maxLength={1500} onChange={(e) => poner('historia', e.target.value)}
            placeholder="Ej: Todo partió en la cocina de mi casa, con el cuaderno de recetas de mi abuela..." />
          <span className="contador">{f.historia.length}/1500</span>
        </label>
      </div>

      <div className="caja">
        <h2>Despacho</h2>
        <div className="dos">
          <label>¿Hasta dónde despachas?
            <select value={f.radio} onChange={(e) => poner('radio', Number(e.target.value))}>
              {RADIOS.map(([km, txt]) => <option key={km} value={km}>{txt}</option>)}
            </select>
          </label>
          <label>Costo del despacho
            <input type="number" min={0} max={20000} step={10} value={f.costo} disabled={f.radio === 0}
              onChange={(e) => poner('costo', e.target.value === '' ? '' : Number(e.target.value))} />
          </label>
        </div>
      </div>

      <div className="caja">
        <div className="fila" style={{ justifyContent: 'space-between' }}>
          <h2>Horarios</h2>
          <button type="button" className="enlace" onClick={copiarLunes} disabled={!f.horarios[1].abierto}>Copiar el horario del lunes a todos</button>
        </div>
        {DIAS.map(([d, nombre]) => (
          <Horario key={d}>
            <label className="dia"><input type="checkbox" checked={f.horarios[d].abierto} onChange={(e) => ponerDia(d, 'abierto', e.target.checked)} />{nombre}</label>
            {f.horarios[d].abierto ? (
              <>
                <input type="time" aria-label={`${nombre}, abre`} value={f.horarios[d].abre} onChange={(e) => ponerDia(d, 'abre', e.target.value)} />
                <input type="time" aria-label={`${nombre}, cierra`} value={f.horarios[d].cierra} onChange={(e) => ponerDia(d, 'cierra', e.target.value)} />
              </>
            ) : <span className="cerrado">Cerrado</span>}
          </Horario>
        ))}
      </div>

      {/* Días cerrados: vacaciones o feriados. Se guardan al tiro */}
      <div className="caja">
        <h2>Días cerrados</h2>
        <small>Vacaciones, feriados o días que no vas a atender. Esos días nadie puede programar pedidos y tu página lo avisa.</small>
        {t.diasCerrados?.length > 0 ? (
          <div className="cerrados">
            {t.diasCerrados.map((c) => (
              <div className="cerrado-item" key={c.id}>
                <span><b>{rango(c)}</b>{c.motivo ? `, ${c.motivo}` : ''}{c.desde <= hoy ? ' (ahora)' : ''}</span>
                <button type="button" className="enlace peligro" onClick={() => quitarCerrado(c)} aria-label={`Quitar ${rango(c)}`}>Quitar</button>
              </div>
            ))}
          </div>
        ) : <p className="nota" style={{ margin: 0 }}>No tienes días cerrados.</p>}
        <div className="nuevo-cerrado">
          <label>Desde
            <input type="date" min={hoy} value={nuevoCerrado.desde} onChange={(e) => setNuevoCerrado({ ...nuevoCerrado, desde: e.target.value })} />
          </label>
          <label>Hasta
            <input type="date" min={nuevoCerrado.desde || hoy} value={nuevoCerrado.hasta} onChange={(e) => setNuevoCerrado({ ...nuevoCerrado, hasta: e.target.value })} />
          </label>
          <label>Motivo (opcional)
            <input maxLength={80} value={nuevoCerrado.motivo} onChange={(e) => setNuevoCerrado({ ...nuevoCerrado, motivo: e.target.value })} placeholder="Ej: Vacaciones" />
          </label>
          <Boton variante="contorno" onClick={agregarCerrado} disabled={agregando}>{agregando ? 'Agregando...' : 'Agregar'}</Boton>
        </div>
        {avisoCerrado && <p role="alert" style={{ color: 'var(--color-error)', fontWeight: 600, margin: 0, fontSize: 14 }}>{avisoCerrado}</p>}
      </div>

      <div className="caja">
        <h2>Tema de la tienda</h2>
        <Temas>
          {Object.entries(TEMAS).map(([id, tm]) => (
            <button key={id} type="button" aria-pressed={f.tema === id} onClick={() => poner('tema', id)}>
              <span className="muestras">{[tm.principal, tm.fondo, tm.acento].map((c) => <i key={c} style={{ background: c }} />)}</span>
              {tm.nombre}
            </button>
          ))}
        </Temas>
        <small>Son los colores de la cabecera de tu página.</small>
      </div>

      <div className="caja">
        <h2>Seguridad</h2>
        <p style={{ margin: 0 }}>La verificación en dos pasos está siempre activa para las pastelerías. Puedes cerrar los dispositivos de confianza en <Link to="/cuenta" style={{ color: 'var(--color-primario)' }}>Mi cuenta</Link>.</p>
      </div>

      <Barra>
        {error && <span role="alert" style={{ color: 'var(--color-error)', fontWeight: 600 }}>{error}</span>}
        <span role="status" className="nota">{estado === 'cambios' ? 'Cambios sin guardar' : 'Todo guardado'}</span>
        <Boton type="submit" disabled={guardando || estado === 'guardado'}>{guardando ? 'Guardando...' : 'Guardar cambios'}</Boton>
      </Barra>
    </Marco>
  );
}
