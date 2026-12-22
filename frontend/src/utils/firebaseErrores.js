// Mensajes de Firebase Auth en español y sin revelar de más
// (por ejemplo, no decimos si el correo existe o no al ingresar).
const MENSAJES = {
  'auth/invalid-credential': 'Correo o contraseña incorrectos.',
  'auth/wrong-password': 'Correo o contraseña incorrectos.',
  'auth/user-not-found': 'Correo o contraseña incorrectos.',
  'auth/invalid-email': 'Ese correo no es válido.',
  'auth/weak-password': 'La contraseña es muy débil. Usa al menos 8 caracteres.',
  'auth/email-already-in-use': 'Ese correo ya tiene una cuenta.',
  'auth/too-many-requests': 'Demasiados intentos. Espera unos minutos e intenta de nuevo.',
  'auth/user-disabled': 'Esta cuenta está desactivada. Escríbenos si crees que es un error.',
  'auth/network-request-failed': 'No hay conexión. Revisa tu internet.',
  'auth/missing-email': 'Escribe tu correo.',
  'auth/unauthorized-continue-uri': 'Falta autorizar esta dirección en Firebase (Dominios autorizados).',
};

// Traduce el código de error de Firebase; si no lo conoce, da un mensaje general.
export function mensajeFirebase(codigo) {
  return MENSAJES[codigo] || 'No pudimos completar la acción. Intenta de nuevo.';
}
