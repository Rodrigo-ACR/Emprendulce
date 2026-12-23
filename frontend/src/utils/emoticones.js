// Cara y palabra para cada nota de una reseña (las mismas del prototipo de Emprendulce).
// Índice = estrellas (1 a 5). Las caras están en assets/svg/svg-emoticones.
export const CARAS = ['', 'emoji-05', 'emoji-10', 'emoji-01', 'emoji-18', 'emoji-11'];
export const NOTAS = ['', 'Muy malo', 'Malo', 'Normal', 'Muy rico', '¡Increíble!'];

/** Devuelve { cara, nota } para unas estrellas (redondea y deja entre 1 y 5). */
export function emocion(estrellas) {
  const n = Math.min(5, Math.max(1, Math.round(Number(estrellas) || 0)));
  return { cara: CARAS[n], nota: NOTAS[n] };
}
