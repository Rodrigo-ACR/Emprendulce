// Pesos chilenos: 19990 -> "$19.990"
const clp = new Intl.NumberFormat('es-CL', { style: 'currency', currency: 'CLP', maximumFractionDigits: 0 });
export const pesos = (n) => clp.format(n);

// Quita etiquetas HTML de un texto escrito por la persona (reseñas, comentarios).
// React ya escapa lo que muestra; esto es una capa extra antes de mandarlo al servidor.
export const sinHtml = (t) => String(t).replace(/<[^>]*>/g, '').trim();

// ca****@gmail.com
// Deja las 2 primeras letras y el dominio, para mostrar a quién se mandó algo sin revelar el correo.
export function ocultarCorreo(correo) {
  const [u, d] = String(correo).split('@');
  if (!d) return correo;
  return `${u.slice(0, 2)}****@${d}`;
}
