import { useState } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Mono from '../../components/Mono/Mono.jsx';
import CodigoDosPasos from '../../components/CodigoDosPasos/CodigoDosPasos.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import { useSesion } from '../../hooks/useSesion.jsx';

const Tarjeta = styled.form`
  max-width: 420px;
  margin: 0 auto;
  padding-top: calc(var(--esp-6) + var(--esp-6)) !important;   /* espacio para el mono que se monta encima */
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-xl);
  padding: var(--esp-6);
  display: grid;
  gap: var(--esp-3);
  h1 { text-align: center; font-size: var(--tam-xl); }
  label { font-size: var(--tam-s); font-weight: 600; }
  input {
    height: 46px;
    border: 1.5px solid var(--color-borde);
    border-radius: var(--radio-m);
    padding: 0 var(--esp-3);
    background: var(--color-fondo);
    &:focus { outline: none; border-color: var(--color-primario); box-shadow: var(--foco); }
  }
`;
// Campo de contraseña con el botón Mostrar/Ocultar adentro
const ConBoton = styled.div`
  position: relative;
  input { width: 100%; padding-right: 90px; }
  button {
    position: absolute; right: 8px; top: 50%; transform: translateY(-50%);
    border: none; background: none; color: var(--color-primario);
    font-family: var(--fuente-botones); font-weight: 600;
  }
`;

const Error = styled.p`
  color: var(--color-error);
  font-size: var(--tam-s);
  margin: 0;
`;

// Página para ingresar con correo y contraseña.
// paso2 guarda los datos cuando el servidor pide el código; ahí se abre la ventana del código.
export default function Ingresar() {
  const { ingresar, verificarCodigo, reenviarCodigo, recuperarClave } = useSesion();
  const [recuperar, setRecuperar] = useState(false);     // ventana "¿Olvidaste tu contraseña?"
  const [correoRec, setCorreoRec] = useState('');
  const [estadoRec, setEstadoRec] = useState({ enviando: false, listo: false, error: '' });
  const [correo, setCorreo] = useState('');
  const [clave, setClave] = useState('');
  const [error, setError] = useState('');
  const [enviando, setEnviando] = useState(false);
  const [paso2, setPaso2] = useState(null); // { correoOculto } cuando pide el código
  const [verClave, setVerClave] = useState(false);       // contraseña en letras (el mono se tapa)
  const [escribiendo, setEscribiendo] = useState(false); // algún campo tiene el cursor (el mono mira abajo)
  const ir = useNavigate();
  const volver = useLocation().state?.volver || '/';

  // Al presionar Ingresar: valida con Firebase y pregunta a Usuarios si hace falta el código.
  // Si no hace falta, vuelve a la página donde estaba; si hace falta, abre la ventana del código.
  const enviar = async (e) => {
    e.preventDefault();
    setError('');
    setEnviando(true);
    try {
      const r = await ingresar(correo.trim(), clave);
      if (r.pideCodigo) setPaso2(r);
      else ir(volver, { replace: true });
    } catch (err) {
      // Mensaje igual para correo o clave malos: no le decimos a un atacante cuál falló.
      setError(err.message || 'Correo o contraseña incorrectos.');
    } finally {
      setEnviando(false);
    }
  };

  // Abre la ventana de recuperar con el correo que ya había escrito
  const abrirRecuperar = () => {
    setCorreoRec(correo.trim());
    setEstadoRec({ enviando: false, listo: false, error: '' });
    setRecuperar(true);
  };

  // Manda el enlace para crear una contraseña nueva. El mensaje es el mismo exista o no la cuenta.
  const enviarRecuperar = async (e) => {
    e.preventDefault();
    setEstadoRec({ enviando: true, listo: false, error: '' });
    try {
      await recuperarClave(correoRec.trim());
      setEstadoRec({ enviando: false, listo: true, error: '' });
    } catch (err) {
      setEstadoRec({ enviando: false, listo: false, error: err.message });
    }
  };

  return (
    <>
      {/* El mono va arriba de la tarjeta; tocarlo muestra u oculta la contraseña */}
      <Mono tapado={verClave} escribiendo={escribiendo} alTocar={() => setVerClave(!verClave)} />
      <Tarjeta onSubmit={enviar} noValidate onFocus={() => setEscribiendo(true)} onBlur={() => setEscribiendo(false)}>
        <h1>Hola de nuevo</h1>
        <label htmlFor="correo">Correo</label>
        <input id="correo" type="email" autoComplete="email" value={correo} onChange={(e) => setCorreo(e.target.value)} required maxLength={120} />
        <label htmlFor="clave">Contraseña</label>
        <ConBoton>
          <input id="clave" type={verClave ? 'text' : 'password'} autoComplete="current-password" value={clave} onChange={(e) => setClave(e.target.value)} required maxLength={128} />
          <button type="button" onClick={() => setVerClave(!verClave)}>{verClave ? 'Ocultar' : 'Mostrar'}</button>
        </ConBoton>
        {error && (
          <Error role="alert">
            {error}{' '}
            {error.startsWith('Completa tu registro') && <Link to="/registro" style={{ color: 'var(--color-primario)' }}>Completar ahora</Link>}
          </Error>
        )}
        <button type="button" onClick={abrirRecuperar}
          style={{ justifySelf: 'end', border: 'none', background: 'none', padding: 0, color: 'var(--color-primario)', fontWeight: 600, fontSize: 'var(--tam-s)', cursor: 'pointer' }}>
          ¿Olvidaste tu contraseña?
        </button>
        <Boton type="submit" grande ancho disabled={enviando || !correo || !clave}>
          {enviando ? 'Entrando...' : 'Ingresar'}
        </Boton>
        <p style={{ textAlign: 'center', fontSize: 'var(--tam-s)', margin: 0 }}>
          ¿No tienes cuenta? <Link to="/registro" style={{ color: 'var(--color-primario)', fontWeight: 600 }}>Créala aquí</Link>
        </p>
      </Tarjeta>

      {/* Ventana para pedir el enlace de contraseña nueva (lo manda Firebase, gratis) */}
      <Modal abierto={recuperar} alCerrar={() => setRecuperar(false)} titulo="Recupera tu contraseña">
        {estadoRec.listo ? (
          <div style={{ display: 'grid', gap: 'var(--esp-3)' }}>
            <p style={{ margin: 0 }}>
              Si <b>{correoRec.trim()}</b> tiene una cuenta, te llegará un enlace para crear una contraseña nueva.
              Revisa también la carpeta de spam.
            </p>
            <Boton type="button" ancho onClick={() => setRecuperar(false)}>Entendido</Boton>
          </div>
        ) : (
          <form onSubmit={enviarRecuperar} noValidate style={{ display: 'grid', gap: 'var(--esp-3)' }}>
            <label htmlFor="correo-rec">Tu correo</label>
            <input id="correo-rec" type="email" autoComplete="email" value={correoRec} maxLength={120}
              onChange={(e) => setCorreoRec(e.target.value)} required
              style={{ height: 46, border: '1.5px solid var(--color-borde)', borderRadius: 'var(--radio-m)', padding: '0 var(--esp-3)', background: 'var(--color-fondo)' }} />
            {estadoRec.error && <Error role="alert">{estadoRec.error}</Error>}
            <Boton type="submit" ancho disabled={estadoRec.enviando || !correoRec.trim()}>
              {estadoRec.enviando ? 'Enviando...' : 'Mandarme el enlace'}
            </Boton>
          </form>
        )}
      </Modal>

      <Modal abierto={!!paso2} alCerrar={() => setPaso2(null)} titulo="Verificación en dos pasos">
        {paso2 && (
          <CodigoDosPasos
            correoOculto={paso2.correoOculto}
            alVerificar={async (codigo, confiar) => {
              await verificarCodigo(codigo, confiar);
              ir(volver, { replace: true });
            }}
            alCancelar={() => setPaso2(null)}
            alReenviar={reenviarCodigo}
          />
        )}
      </Modal>
    </>
  );
}
