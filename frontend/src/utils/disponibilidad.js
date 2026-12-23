/*
 * Horarios y disponibilidad de una pastelería, siempre con la hora de Chile
 * (así una persona con el computador en otra zona horaria ve lo mismo).
 */

const ZONA = 'America/Santiago';
const MESES = ['ene', 'feb', 'mar', 'abr', 'may', 'jun', 'jul', 'ago', 'sep', 'oct', 'nov', 'dic'];
const DIAS = ['domingo', 'lunes', 'martes', 'miércoles', 'jueves', 'viernes', 'sábado'];

/** Fecha (AAAA-MM-DD), día de la semana (0 domingo) y hora (HH:MM) de este momento en Chile. */
export function ahoraEnChile(fecha = new Date()) {
  const partes = Object.fromEntries(new Intl.DateTimeFormat('en-CA', {
    timeZone: ZONA, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23', weekday: 'short',
  }).formatToParts(fecha).map((p) => [p.type, p.value]));
  const dia = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].indexOf(partes.weekday);
  return { fecha: `${partes.year}-${partes.month}-${partes.day}`, dia, hora: `${partes.hour}:${partes.minute}` };
}

/** "2027-01-20" pasa a "20 ene". */
export function fechaCorta(iso) {
  const [, m, d] = String(iso).split('-').map(Number);
  return m && d ? `${d} ${MESES[m - 1]}` : iso;
}

/** El período cerrado que incluye hoy (o null). */
export function cerradoHoy(disponibilidad, hoy = ahoraEnChile().fecha) {
  return (disponibilidad?.cerrados || []).find((c) => c.desde <= hoy && hoy <= c.hasta) || null;
}

/**
 * Si está abierta en este momento y un texto corto para mostrar.
 * 1. Pausada o en un período cerrado: cerrada.
 * 2. Si hoy atiende y la hora está dentro del horario: abierta, con la hora de cierre.
 * 3. Si no: cerrada, con el próximo día y hora en que abre (buscando hasta 7 días).
 */
export function estadoAhora(horarios = [], disponibilidad = null, momento = ahoraEnChile()) {
  if (disponibilidad?.pausada) return { abierta: false, texto: 'No está recibiendo pedidos por ahora' };
  const cerrado = cerradoHoy(disponibilidad, momento.fecha);
  if (cerrado) return { abierta: false, texto: `Cerrado hasta el ${fechaCorta(cerrado.hasta)}` };
  if (!horarios.length) return { abierta: null, texto: '' };
  const hoy = horarios.find((h) => h.dia === momento.dia);
  if (hoy && momento.hora >= hoy.abre && momento.hora < hoy.cierra) return { abierta: true, texto: `Abierto ahora, cierra a las ${hoy.cierra}` };
  if (hoy && momento.hora < hoy.abre) return { abierta: false, texto: `Cerrado ahora, abre hoy a las ${hoy.abre}` };
  for (let i = 1; i <= 7; i += 1) {
    const d = (momento.dia + i) % 7;
    const h = horarios.find((x) => x.dia === d);
    if (h) return { abierta: false, texto: `Cerrado ahora, abre ${i === 1 ? 'mañana' : `el ${DIAS[d]}`} a las ${h.abre}` };
  }
  return { abierta: false, texto: 'Cerrado ahora' };
}
