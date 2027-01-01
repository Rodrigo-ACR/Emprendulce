/*
 * Fechas y horas siempre en hora de Chile, esté donde esté el computador de la persona.
 * El servidor guarda todo en UTC; aquí se convierte para mostrar y para mandar.
 */

const ZONA = 'America/Santiago';

/** Da formato a una fecha del servidor en hora de Chile. opciones: las de Intl.DateTimeFormat. */
export function formatearChile(fecha, opciones = {}) {
  if (!fecha) return '';
  const d = fecha instanceof Date ? fecha : new Date(fecha);
  if (Number.isNaN(d.getTime())) return '';
  return new Intl.DateTimeFormat('es-CL', { timeZone: ZONA, hourCycle: 'h23', ...opciones }).format(d);
}

/** "22:00" */
export function horaChile(fecha) {
  return formatearChile(fecha, { hour: '2-digit', minute: '2-digit' });
}

/** "26-12-2026" */
export function fechaChile(fecha) {
  return formatearChile(fecha, { day: '2-digit', month: '2-digit', year: 'numeric' });
}

/** "26-12-2026, 22:00" */
export function fechaHoraChile(fecha) {
  return formatearChile(fecha, { day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit' });
}

/** Cuántos minutos va Chile respecto de UTC en ese momento (-180 en verano, -240 en invierno). */
function desfaseChile(ms) {
  const p = Object.fromEntries(new Intl.DateTimeFormat('en-US', {
    timeZone: ZONA, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(new Date(ms)).map((x) => [x.type, x.value]));
  const comoUtc = Date.UTC(+p.year, +p.month - 1, +p.day, +p.hour, +p.minute);
  return Math.round((comoUtc - ms) / 60000);
}

/**
 * Fecha ("2027-01-20") y hora ("14:00") elegidas en Chile, a ISO en UTC para el servidor.
 * No usa la zona del computador: 14:00 siempre son las 14:00 de Chile.
 */
export function chileAIso(fecha, hora) {
  const [a, m, d] = fecha.split('-').map(Number);
  const [h, mi] = hora.split(':').map(Number);
  const comoUtc = Date.UTC(a, m - 1, d, h, mi);
  // Se calcula dos veces por si el cambio de hora cae justo entre medio
  let ms = comoUtc - desfaseChile(comoUtc) * 60000;
  ms = comoUtc - desfaseChile(ms) * 60000;
  return new Date(ms).toISOString();
}

/** Hoy en Chile más n días, en formato AAAA-MM-DD (para el calendario del pago). */
export function diaChile(sumar = 0) {
  const p = Object.fromEntries(new Intl.DateTimeFormat('en-CA', {
    timeZone: ZONA, year: 'numeric', month: '2-digit', day: '2-digit',
  }).formatToParts(new Date()).map((x) => [x.type, x.value]));
  const d = new Date(Date.UTC(+p.year, +p.month - 1, +p.day + sumar));
  return d.toISOString().slice(0, 10);
}
