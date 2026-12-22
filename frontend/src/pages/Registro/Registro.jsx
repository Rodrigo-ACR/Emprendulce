import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Mono from '../../components/Mono/Mono.jsx';
import { useSesion } from '../../hooks/useSesion.jsx';

const Tarjeta = styled.form`
  max-width: 460px;
  margin: 0 auto;
  padding-top: calc(var(--esp-6) + var(--esp-6)) !important;   /* espacio para el mono que se monta encima */
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-xl);
  padding: var(--esp-6);
  display: grid;
  gap: var(--esp-3);
  h1 { text-align: center; font-size: var(--tam-xl); }
  @media (max-width: 480px) { padding: var(--esp-5); }
`;
const Campo = styled.label`
  display: grid;
  gap: var(--esp-1);
  font-size: var(--tam-s);
  font-weight: 600;
  input {
    height: 46px;
    border: 1.5px solid var(--color-borde);
    border-radius: var(--radio-m);
    padding: 0 var(--esp-3);
    background: var(--color-fondo);
    font-weight: 400;
    &:focus { outline: none; border-color: var(--color-primario); box-shadow: var(--foco); }
    &[aria-invalid='true'] { border-color: var(--color-error); }
  }
  small { font-weight: 400; color: var(--color-texto-suave); }
`;
const ConOjo = styled.div`
  position: relative;
  input { width: 100%; padding-right: 48px; }
  button { position: absolute; right: 6px; top: 50%; transform: translateY(-50%); border: none; background: none; padding: 6px; }
`;
const Medidor = styled.div`
  height: 6px;
  border-radius: var(--radio-pildora);
  background: var(--color-borde);
  overflow: hidden;
  span { display: block; height: 100%; width: ${(p) => p.$nivel * 25}%; background: ${(p) => ['var(--color-error)', 'var(--color-error)', 'var(--color-acento)', 'var(--color-exito)', 'var(--color-exito)'][p.$nivel]}; transition: width 0.2s; }
`;
const Marca = styled.label`
  display: flex;
  gap: var(--esp-2);
  align-items: flex-start;
  font-size: var(--tam-s);
  input { margin-top: 4px; accent-color: var(--color-primario); }
  a { color: var(--color-primario); font-weight: 600; }
`;
const Error = styled.p`
  color: var(--color-error);
  font-size: var(--tam-s);
  font-weight: 600;
  margin: 0;
`;

/** 0 a 4 según largo, mayúsculas, números y símbolos. */
function fuerza(c) {
  let n = 0;
  if (c.length >= 8) n++;
  if (c.length >= 12) n++;
  if (/[A-Z]/.test(c) && /[a-z]/.test(c)) n++;
  if (/\d/.test(c) && /[^A-Za-z0-9]/.test(c)) n++;
  return Math.min(n, 4);
}
const NOMBRES_FUERZA = ['Muy débil', 'Débil', 'Más o menos', 'Buena', 'Muy buena'];

// Página para crear una cuenta de clienta. d guarda todo lo escrito en el formulario.
export default function Registro() {
  const { registrar, completarRegistro, reenviarConfirmacion, salir } = useSesion();
  const [porConfirmar, setPorConfirmar] = useState(null);  // correo al que mandamos el enlace de confirmación
  const [aviso, setAviso] = useState('');
  const [espera, setEspera] = useState(0);                 // segundos para poder reenviar el correo
  const ir = useNavigate();
  const [d, setD] = useState({ nombre: '', correo: '', telefono: '', clave: '', clave2: '', terminos: false, ofertas: false });
  const [ver, setVer] = useState(false);                 // contraseñas en letras (el mono se tapa)
  const [escribiendo, setEscribiendo] = useState(false); // algún campo tiene el cursor (el mono mira abajo)
  const [error, setError] = useState('');
  const [enviando, setEnviando] = useState(false);
  // Guarda lo que se escribe en el campo k (si es casilla, guarda marcado o no).
  const cambiar = (k) => (e) => setD({ ...d, [k]: e.target.type === 'checkbox' ? e.target.checked : e.target.value });

  // Revisiones en vivo: fuerza de la contraseña, teléfono, contraseñas iguales y nombre sin < >.
  // listo = se puede enviar (el botón se activa solo cuando todo está bien).
  const nivel = fuerza(d.clave);
  const telefonoMalo = d.telefono && !/^\+?[0-9]{8,14}$/.test(d.telefono.replace(/\s/g, ''));
  const distintas = d.clave2 && d.clave !== d.clave2;
  const nombreMalo = /[<>]/.test(d.nombre);
  const listo = d.nombre.trim() && d.correo && d.clave.length >= 8 && !distintas && !telefonoMalo && !nombreMalo && d.terminos;

  // Datos del perfil, limpios (sin espacios de más). La contraseña solo va a Firebase.
  const datosPerfil = () => ({
    nombre: d.nombre.trim(),
    correo: d.correo.trim(),
    clave: d.clave,
    telefono: d.telefono ? d.telefono.replace(/\s/g, '') : null,
    aceptaOfertas: d.ofertas,
  });

  // Cuenta 30 segundos antes de dejar reenviar el correo de confirmación
  const contarEspera = () => {
    setEspera(30);
    const t = setInterval(() => setEspera((s) => { if (s <= 1) { clearInterval(t); return 0; } return s - 1; }), 1000);
  };

  // "Ya lo confirmé": revisa con Firebase que abrió el enlace y recién ahí crea el perfil
  const yaConfirme = async () => {
    setError(''); setAviso(''); setEnviando(true);
    try {
      await completarRegistro(datosPerfil());
      ir('/cuenta', { replace: true });
    } catch (err) {
      setError(err.message);
    } finally {
      setEnviando(false);
    }
  };

  // "Reenviar el correo"
  const reenviar = async () => {
    setError(''); setAviso('');
    try {
      await reenviarConfirmacion();
      setAviso('Te mandamos otro correo. Revisa también la carpeta de spam.');
      contarEspera();
    } catch (err) {
      setError(err.message);
    }
  };

  // "Usar otro correo": cierra la cuenta a medio crear en este navegador y vuelve al formulario
  const otroCorreo = async () => {
    await salir();
    setPorConfirmar(null); setError(''); setAviso('');
  };

  // Al presionar Crear cuenta: limpia los datos (sin espacios de más) y llama a registrar.
  // Si sale bien va a Mi cuenta; si no, muestra el error.
  const enviar = async (e) => {
    e.preventDefault();
    if (!listo) return;
    setError('');
    setEnviando(true);
    try {
      const r = await registrar(datosPerfil());
      // Si falta confirmar el correo, se muestra la pantalla "Revisa tu correo"
      if (r.verificarCorreo) { setPorConfirmar(r.correo); contarEspera(); }
      else ir('/cuenta', { replace: true });
    } catch (err) {
      setError(err.message);
    } finally {
      setEnviando(false);
    }
  };

  // Pantalla "Revisa tu correo": la cuenta existe en Firebase, pero el perfil se crea recién al confirmar
  if (porConfirmar) {
    return (
      <Tarjeta as="section" aria-labelledby="t-confirmar" style={{ paddingTop: 'var(--esp-6)' }}>
        <h1 id="t-confirmar">Revisa tu correo</h1>
        <p style={{ margin: 0, textAlign: 'center' }}>
          Te mandamos un enlace a <b>{porConfirmar}</b>. Ábrelo para confirmar que el correo es tuyo y vuelve aquí.
        </p>
        <p style={{ margin: 0, textAlign: 'center', fontSize: 'var(--tam-s)', color: 'var(--color-texto-suave)' }}>
          Si no lo ves en unos minutos, revisa la carpeta de spam.
        </p>
        {error && <Error role="alert">{error}</Error>}
        {aviso && <p role="status" style={{ margin: 0, fontSize: 'var(--tam-s)', color: 'var(--color-exito)', fontWeight: 600 }}>{aviso}</p>}
        <Boton type="button" grande ancho onClick={yaConfirme} disabled={enviando}>{enviando ? 'Revisando...' : 'Ya lo confirmé'}</Boton>
        <Boton type="button" variante="contorno" ancho onClick={reenviar} disabled={espera > 0}>
          {espera > 0 ? `Reenviar el correo (${espera} s)` : 'Reenviar el correo'}
        </Boton>
        <button type="button" onClick={otroCorreo} style={{ border: 'none', background: 'none', color: 'var(--color-primario)', fontWeight: 600, cursor: 'pointer' }}>
          Usar otro correo
        </button>
      </Tarjeta>
    );
  }

  return (
    <>
    {/* El mono va arriba de la tarjeta; tocarlo muestra u oculta las contraseñas */}
    <Mono tapado={ver} escribiendo={escribiendo} alTocar={() => setVer(!ver)} />
    <Tarjeta onSubmit={enviar} noValidate onFocus={() => setEscribiendo(true)} onBlur={() => setEscribiendo(false)}>
      <h1>Crea tu cuenta</h1>

      <Campo>Nombre
        <input value={d.nombre} onChange={cambiar('nombre')} autoComplete="name" maxLength={80} aria-invalid={nombreMalo} required />
        {nombreMalo && <small style={{ color: 'var(--color-error)' }}>El nombre no puede tener &lt; ni &gt;</small>}
      </Campo>
      <Campo>Correo
        <input type="email" value={d.correo} onChange={cambiar('correo')} autoComplete="email" maxLength={120} required />
      </Campo>
      <Campo>Teléfono <small>(opcional, para avisarte de tu pedido)</small>
        <input type="tel" value={d.telefono} onChange={cambiar('telefono')} autoComplete="tel" placeholder="+56 9 1234 5678" maxLength={16} aria-invalid={!!telefonoMalo} />
        {telefonoMalo && <small style={{ color: 'var(--color-error)' }}>Escribe entre 8 y 14 números, con o sin +56</small>}
      </Campo>
      <Campo>Contraseña
        <ConOjo>
          <input type={ver ? 'text' : 'password'} value={d.clave} onChange={cambiar('clave')} autoComplete="new-password" minLength={8} maxLength={128} required />
          <button type="button" onClick={() => setVer(!ver)} aria-label={ver ? 'Ocultar contraseña' : 'Mostrar contraseña'}>
            <Icono nombre={ver ? 'ojo-cerrado' : 'ojo'} tam={22} />
          </button>
        </ConOjo>
        {d.clave && (
          <>
            <Medidor $nivel={nivel}><span /></Medidor>
            <small>{d.clave.length < 8 ? 'Mínimo 8 caracteres' : NOMBRES_FUERZA[nivel]}</small>
          </>
        )}
      </Campo>
      <Campo>Repite la contraseña
        <input type={ver ? 'text' : 'password'} value={d.clave2} onChange={cambiar('clave2')} autoComplete="new-password" maxLength={128} aria-invalid={!!distintas} required />
        {distintas && <small style={{ color: 'var(--color-error)' }}>No son iguales</small>}
      </Campo>

      <Marca><input type="checkbox" checked={d.terminos} onChange={cambiar('terminos')} />
        <span>Acepto los <Link to="/terminos">términos</Link> y la <Link to="/privacidad">política de privacidad</Link>.</span>
      </Marca>
      <Marca><input type="checkbox" checked={d.ofertas} onChange={cambiar('ofertas')} />
        <span>Quiero que me avisen de packs sorpresa cerca de mí.</span>
      </Marca>

      {error && <Error role="alert">{error}</Error>}
      <Boton type="submit" grande ancho disabled={!listo || enviando}>{enviando ? 'Creando tu cuenta...' : 'Crear cuenta'}</Boton>
      <p style={{ textAlign: 'center', fontSize: 'var(--tam-s)', margin: 0 }}>
        ¿Ya tienes cuenta? <Link to="/ingresar" style={{ color: 'var(--color-primario)', fontWeight: 600 }}>Ingresa</Link>
      </p>
    </Tarjeta>
    </>
  );
}
