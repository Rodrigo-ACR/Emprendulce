// Color de las estrellas según el promedio (igual que la vista v_pastelerias_publicas).
export function colorEstrellas(promedio) {
  if (promedio >= 4.8) return 'ultra';
  if (promedio >= 4) return 'verde';
  if (promedio >= 3) return 'amarilla';
  return 'roja';
}
