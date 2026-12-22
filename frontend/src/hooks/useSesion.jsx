import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  onAuthStateChanged, signInWithEmailAndPassword, createUserWithEmailAndPassword, signOut,
  sendEmailVerification, sendPasswordResetEmail,
} from 'firebase/auth';
import { auth, firebaseListo } from '../services/firebase.js';
import { api, ErrorApi } from '../services/api.js';
import { mensajeFirebase } from '../utils/firebaseErrores.js';

// Sesión de la persona: quién es, su rol y la verificación en dos pasos.
// Flujo:
//  1. Firebase valida correo y contraseña.
//  2. El microservicio de Usuarios dice si hace falta el código (POST /usuarios/sesion).
//  3. Si hace falta, se valida con POST /usuarios/dos-pasos/verificar.
const Contexto = createContext(null);

// A dónde vuelve la persona después de abrir el enlace del correo (confirmar correo o nueva contraseña).
// localhost ya viene autorizado en Firebase; en producción hay que agregar el dominio real en
// Firebase > Authentication > Configuración > Dominios autorizados.
const volverA = () => ({ url: `${window.location.origin}/ingresar` });

// Guarda la sesión y la comparte con toda la web.
export function ProveedorSesion({ children }) {
  const [usuario, setUsuario] = useState(null); // { id, nombre, rol, avatar }
  const [cargando, setCargando] = useState(firebaseListo);

  useEffect(() => {
    // Cada vez que Firebase cambia (alguien entra, sale o se abre la web con sesión),
    // pregunta a Usuarios quién es. Solo lo deja como "con sesión" si ya pasó los dos pasos.
    if (!auth) return;
    return onAuthStateChanged(auth, async (fb) => {
      if (!fb) { setUsuario(null); setCargando(false); return; }
      try {
        const yo = await api('/usuarios/yo');
        setUsuario(yo.verificado ? yo : null);
      } catch {
        setUsuario(null);
      } finally {
        setCargando(false);
      }
    });
  }, []);

  // Ingresar: 1) Firebase revisa correo y contraseña. 2) Usuarios dice si hace falta el código.
  // Devuelve { pideCodigo: true, correoOculto } o { pideCodigo: false }.
  const ingresar = useCallback(async (correo, clave) => {
    if (!auth) throw new Error('Falta configurar Firebase en el archivo .env');
    try {
      await signInWithEmailAndPassword(auth, correo, clave);
    } catch (e) {
      throw new Error(mensajeFirebase(e.code));
    }
    const r = await api('/usuarios/sesion', { metodo: 'POST' });
    if (r.pideCodigo) return { pideCodigo: true, correoOculto: r.correoOculto };
    setUsuario(r.usuario);
    return { pideCodigo: false };
  }, []);

  /**
   * Crea el perfil en Usuarios para la cuenta de Firebase actual, que ya tiene que tener el correo confirmado.
   * 1. Recarga la cuenta para saber si ya abrió el enlace del correo.
   * 2. Pide un token nuevo (el viejo todavía dice email_verified = false).
   * 3. Crea el perfil (409 = ya lo tenía: seguimos) e inicia la sesión.
   */
  const completarRegistro = useCallback(async ({ nombre, telefono, aceptaOfertas }) => {
    const fb = auth?.currentUser;
    if (!fb) throw new Error('Tu sesión se cerró. Ingresa de nuevo con tu correo y contraseña.');
    await fb.reload();
    if (!fb.emailVerified) throw new Error('Todavía no confirmas tu correo. Abre el enlace que te mandamos y vuelve a intentar.');
    await fb.getIdToken(true);
    try {
      await api('/usuarios/registro', { metodo: 'POST', cuerpo: { nombre, telefono, aceptaOfertas } });
    } catch (e) {
      if (!(e instanceof ErrorApi && e.estado === 409)) throw e;
    }
    const r = await api('/usuarios/sesion', { metodo: 'POST' });
    if (r.pideCodigo) return { pideCodigo: true, correoOculto: r.correoOculto };
    setUsuario(r.usuario);
    return { pideCodigo: false };
  }, []);

  /**
   * Crea la cuenta en Firebase y le manda el correo para confirmar que es suyo (hallazgo 3 de la auditoría).
   * Si el correo ya existe en Firebase pero sin perfil (por ejemplo, se registró y no confirmó),
   * entra con esa contraseña y sigue desde donde quedó.
   * Devuelve { verificarCorreo: true, correo } si falta confirmar, o lo mismo que completarRegistro.
   */
  const registrar = useCallback(async (datos) => {
    if (!auth) throw new Error('Falta configurar Firebase en el archivo .env');
    try {
      await createUserWithEmailAndPassword(auth, datos.correo, datos.clave);
    } catch (e) {
      if (e.code !== 'auth/email-already-in-use') throw new Error(mensajeFirebase(e.code));
      try {
        await signInWithEmailAndPassword(auth, datos.correo, datos.clave);
      } catch {
        throw new Error('Ese correo ya tiene una cuenta. Ingresa o recupera tu contraseña.');
      }
    }
    // Esta parte manda el correo de confirmación si todavía no está confirmado
    const fb = auth.currentUser;
    if (!fb.emailVerified) {
      try {
        await sendEmailVerification(fb, volverA());
      } catch (e) {
        throw new Error(mensajeFirebase(e.code));
      }
      return { verificarCorreo: true, correo: fb.email };
    }
    return completarRegistro(datos);
  }, [completarRegistro]);

  // Vuelve a mandar el correo de confirmación (Firebase frena si se pide muy seguido)
  const reenviarConfirmacion = useCallback(async () => {
    if (!auth?.currentUser) throw new Error('Tu sesión se cerró. Vuelve a registrarte con el mismo correo y contraseña.');
    try {
      await sendEmailVerification(auth.currentUser, volverA());
    } catch (e) {
      throw new Error(mensajeFirebase(e.code));
    }
  }, []);

  /**
   * Manda el correo para crear una contraseña nueva.
   * Siempre responde lo mismo, exista o no la cuenta, para no revelar qué correos están registrados.
   * Solo avisa si no hay internet o si se pidió demasiadas veces.
   */
  const recuperarClave = useCallback(async (correo) => {
    if (!auth) throw new Error('Falta configurar Firebase en el archivo .env');
    try {
      await sendPasswordResetEmail(auth, correo, volverA());
    } catch (e) {
      if (['auth/network-request-failed', 'auth/too-many-requests', 'auth/invalid-email'].includes(e.code)) {
        throw new Error(mensajeFirebase(e.code));
      }
    }
  }, []);

  // Manda los 6 números a Usuarios. Si calzan, guarda a la persona como con sesión.
  const verificarCodigo = useCallback(async (codigo, confiarDispositivo) => {
    const r = await api('/usuarios/dos-pasos/verificar', { metodo: 'POST', cuerpo: { codigo, confiarDispositivo } });
    setUsuario(r.usuario);
  }, []);

  // Pide un código nuevo (Usuarios solo deja cada 30 segundos).
  // Cambia los datos de la persona en la web después de una edición (por ejemplo, activar los dos pasos)
  const actualizarUsuario = useCallback((u) => setUsuario((antes) => ({ ...antes, ...u })), []);

  const reenviarCodigo = useCallback(() => api('/usuarios/dos-pasos/reenviar', { metodo: 'POST' }), []);

  // Cierra la sesión en Firebase y borra los datos de la persona en la web.
  // Salir: primero cierra este ingreso en el servidor (así el token deja de servir al tiro),
  // y después en el navegador. Si el servidor no responde, igual se sale en el navegador.
  const salir = useCallback(async () => {
    try { await api('/usuarios/salir', { metodo: 'POST' }); } catch { /* sin conexión: igual se cierra aquí */ }
    if (auth) await signOut(auth);
    setUsuario(null);
  }, []);

  const valor = useMemo(() => ({
    usuario, cargando, ingresar, registrar, completarRegistro, reenviarConfirmacion, recuperarClave,
    verificarCodigo, reenviarCodigo, actualizarUsuario, salir,
  }), [usuario, cargando, ingresar, registrar, completarRegistro, reenviarConfirmacion, recuperarClave,
    verificarCodigo, reenviarCodigo, actualizarUsuario, salir]);
  return <Contexto.Provider value={valor}>{children}</Contexto.Provider>;
}

// Para usar la sesión en cualquier componente: const { usuario, ingresar } = useSesion();
export function useSesion() {
  const c = useContext(Contexto);
  if (!c) throw new Error('useSesion se usa dentro de ProveedorSesion');
  return c;
}
