import { initializeApp } from 'firebase/app';
import { getAuth, browserSessionPersistence, setPersistence } from 'firebase/auth';

// Solo Firebase Auth (plan Spark, gratis). Nada de Storage ni Firestore.
const config = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY,
  authDomain: import.meta.env.VITE_FIREBASE_AUTH_DOMAIN,
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID,
  appId: import.meta.env.VITE_FIREBASE_APP_ID,
};

// true si el .env tiene los datos de Firebase. Sin ellos la web abre igual, pero no deja ingresar.
export const firebaseListo = Boolean(config.apiKey && config.projectId);

// Conexión con Firebase (app) y su parte de cuentas (auth).
export const app = firebaseListo ? initializeApp(config) : null;
export const auth = app ? getAuth(app) : null;

// Los correos que manda Firebase (confirmar correo, nueva contraseña) llegan en español
if (auth) auth.languageCode = 'es';

// La sesión de Firebase dura lo que dure la pestaña: no queda guardada para siempre en el navegador.
if (auth) setPersistence(auth, browserSessionPersistence);
