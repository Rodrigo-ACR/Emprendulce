/*
 * Colores de los avatares.
 * Los avatares son SVG con colores fijos; aquí se leen esos colores, se les pone nombre (Cara, Pelo, Ropa...)
 * y se cambian por los que eligió la persona. Lo que se guarda es un mapa { "#COLOR_ORIGINAL": "#COLOR_NUEVO" }.
 */

// Texto de cada SVG de avatar (se carga una vez, junto con la web)
const TEXTOS = import.meta.glob('../assets/svg/svg-avatares/*.svg', { eager: true, query: '?raw', import: 'default' });

// Paleta rápida del editor (los colores de la marca y tonos de piel y pelo)
export const PALETA = ['#E8708A', '#C95571', '#F4C95D', '#7CC6B0', '#5BA55B', '#9B5DE5', '#90CAF9',
  '#5A3A2E', '#9C6750', '#C68642', '#F6C9A8', '#FFF6EC', '#1F1F1F'];

// Un color válido para guardar: siempre #RRGGBB
const HEX = /^#[0-9A-F]{6}$/;
// Busca los colores dentro del SVG: en fill, stroke y stop-color (como atributo o dentro de style)
const RE_COLOR = /((?:fill|stroke|stop-color)\s*[:=]\s*["']?\s*)(#[0-9a-fA-F]{6}\b|#[0-9a-fA-F]{3}\b|white|black)/g;

/** Texto del SVG de un avatar (vacío si no existe). */
export function textoAvatar(nombre) {
  return TEXTOS[`../assets/svg/svg-avatares/${nombre}.svg`] || '';
}

/** Deja cualquier color escrito como #RRGGBB en mayúscula (white, black y #abc incluidos). */
export function normalizar(c) {
  let v = String(c).toLowerCase();
  if (v === 'white') return '#FFFFFF';
  if (v === 'black') return '#000000';
  if (v.length === 4) v = `#${v[1]}${v[1]}${v[2]}${v[2]}${v[3]}${v[3]}`;
  return v.toUpperCase();
}

/** Colores del dibujo, del que más se usa al que menos. */
export function coloresDe(texto) {
  const cuenta = {};
  for (const m of texto.matchAll(RE_COLOR)) {
    const c = normalizar(m[2]);
    cuenta[c] = (cuenta[c] || 0) + 1;
  }
  return Object.keys(cuenta).sort((a, b) => cuenta[b] - cuenta[a]);
}

/**
 * Revisa un mapa de colores que viene de afuera (servidor o lo guardado):
 * solo quedan pares #RRGGBB válidos. Así en el SVG nunca entra otra cosa que un color.
 */
export function limpiarColores(mapa) {
  const limpio = {};
  if (!mapa || typeof mapa !== 'object') return limpio;
  for (const [a, b] of Object.entries(mapa).slice(0, 40)) {
    const A = String(a).toUpperCase();
    const B = String(b).toUpperCase();
    if (HEX.test(A) && HEX.test(B) && A !== B) limpio[A] = B;
  }
  return limpio;
}

/** El SVG con los colores cambiados según el mapa. */
export function recolorear(texto, mapa) {
  return texto.replace(RE_COLOR, (todo, antes, c) => {
    const nuevo = mapa[normalizar(c)];
    return nuevo ? antes + nuevo : todo;
  });
}

/** Imagen lista para un <img> (data URL) con los colores cambiados. */
export function imagenAvatar(nombre, mapa) {
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(recolorear(textoAvatar(nombre), limpiarColores(mapa)))}`;
}

/* ---------- Ponerle nombre a cada color (qué parte del dibujo es) ---------- */

// Tono, saturación y luz de un color #RRGGBB (para saber si es piel, contorno, blanco...)
function hsl(hex) {
  const r = parseInt(hex.slice(1, 3), 16) / 255;
  const g = parseInt(hex.slice(3, 5), 16) / 255;
  const b = parseInt(hex.slice(5, 7), 16) / 255;
  const mx = Math.max(r, g, b);
  const mn = Math.min(r, g, b);
  const l = (mx + mn) / 2;
  const d = mx - mn;
  let h = 0;
  let s = 0;
  if (d) {
    s = l > 0.5 ? d / (2 - mx - mn) : d / (mx + mn);
    h = mx === r ? (g - b) / d + (g < b ? 6 : 0) : mx === g ? (b - r) / d + 2 : (r - g) / d + 4;
    h *= 60;
  }
  return [h, s * 100, l * 100];
}

// Pasa "rgb(1, 2, 3)" a "#010203" (null si es transparente)
function aHex(rgb) {
  const m = /rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/.exec(rgb || '');
  if (!m || (m[4] !== undefined && Number(m[4]) === 0)) return null;
  return `#${[m[1], m[2], m[3]].map((v) => Number(v).toString(16).padStart(2, '0')).join('').toUpperCase()}`;
}

/*
 * Mide dónde está cada color dentro del dibujo (arriba = pelo, abajo = ropa...).
 * Dibuja el SVG escondido (en una sombra, para que no choque con la página), mide cada pieza y lo guarda en memoria.
 */
const medidas = {};
function medir(nombre) {
  if (medidas[nombre]) return medidas[nombre];
  const info = {};
  if (typeof document === 'undefined') return info;
  const host = document.createElement('div');
  host.style.cssText = 'position:fixed;left:-9999px;top:0;width:200px;height:200px;pointer-events:none';
  document.body.appendChild(host);
  try {
    const sombra = host.attachShadow({ mode: 'open' });
    sombra.innerHTML = textoAvatar(nombre).replace('<svg', '<svg width="200" height="200"');
    const svg = sombra.querySelector('svg');
    if (!svg) return info;
    const R = svg.getBoundingClientRect();
    // 1. Cada pieza suma su tamaño y su altura al color que usa (relleno y borde)
    svg.querySelectorAll('path,rect,circle,ellipse,polygon,polyline,line').forEach((el) => {
      const r = el.getBoundingClientRect();
      if (!r.width && !r.height) return;
      const cs = getComputedStyle(el);
      [aHex(cs.fill), cs.stroke !== 'none' ? aHex(cs.stroke) : null].forEach((hex, k) => {
        if (!hex) return;
        const o = info[hex] || (info[hex] = { x1: 1e9, y1: 1e9, x2: -1e9, y2: -1e9, area: 0, sy: 0 });
        o.x1 = Math.min(o.x1, r.left); o.y1 = Math.min(o.y1, r.top);
        o.x2 = Math.max(o.x2, r.right); o.y2 = Math.max(o.y2, r.bottom);
        const area = k ? (r.width + r.height) * 2 : r.width * r.height;
        o.area += area;
        o.sy += area * (r.top + r.bottom) / 2;
      });
    });
    // 2. Se pasa a proporciones del dibujo: centro vertical (cy), alto, ancho y área
    Object.values(info).forEach((o) => {
      o.cy = ((o.area ? o.sy / o.area : (o.y1 + o.y2) / 2) - R.top) / R.height;
      o.h = (o.y2 - o.y1) / R.height;
      o.w = (o.x2 - o.x1) / R.width;
      o.a = o.area / (R.width * R.height);
    });
  } finally {
    host.remove();
  }
  medidas[nombre] = info;
  return info;
}

// Orden en que salen las partes en el editor
const ORDEN = ['Cara', 'Pelo o cabeza', 'Gorro', 'Ojos y boca', 'Ropa', 'Detalle', 'Contorno', 'Brillos', 'Fondo'];

// Adivina qué parte es un color según su tono y dónde está
function nombreParte(hex, o) {
  const [h, s, l] = hsl(hex);
  const piel = h >= 10 && h <= 45 && s >= 20 && l >= 50 && l <= 90;
  if (l <= 13) return 'Contorno';
  if (!o) return 'Detalle';
  if (o.w > 0.85 && o.h > 0.85) return 'Fondo';
  if (l >= 93 || (s < 8 && l > 80)) return o.cy < 0.35 && o.a > 0.04 ? 'Gorro' : o.cy > 0.65 ? 'Ropa' : 'Brillos';
  if (o.a < 0.02 && o.cy > 0.3 && o.cy < 0.7) return 'Ojos y boca';
  if (piel && o.cy >= 0.28 && o.cy <= 0.68) return 'Cara';
  if (o.cy < 0.34) return 'Pelo o cabeza';
  if (o.cy > 0.68) return 'Ropa';
  if (piel) return 'Cara';
  if (o.h > 0.45 && o.cy < 0.5) return 'Pelo o cabeza';
  return 'Detalle';
}

/** Las partes del avatar: [{ color, nombre }] ordenadas (Cara primero); si se repite el nombre, lleva número. */
export function partesDe(nombre) {
  const info = medir(nombre);
  const lista = coloresDe(textoAvatar(nombre)).map((c) => ({ color: c, tipo: nombreParte(c, info[c]) }));
  lista.sort((x, y) => ORDEN.indexOf(x.tipo) - ORDEN.indexOf(y.tipo));
  const vistos = {};
  return lista.map((p) => {
    vistos[p.tipo] = (vistos[p.tipo] || 0) + 1;
    return { color: p.color, nombre: p.tipo + (vistos[p.tipo] > 1 ? ` ${vistos[p.tipo]}` : '') };
  });
}

/** Vista que resalta una parte: esa con su color y el resto pálido (para ver qué se está pintando). */
export function imagenResaltada(nombre, mapa, color) {
  const texto = textoAvatar(nombre);
  const m = {};
  coloresDe(texto).forEach((c) => {
    m[c] = c === color ? (mapa[c] || c) : (hsl(c)[2] <= 13 ? '#5A3A2E' : '#F1EAE2');
  });
  return `data:image/svg+xml;charset=utf-8,${encodeURIComponent(recolorear(texto, m))}`;
}
