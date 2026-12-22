import { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import styled from 'styled-components';

// Caja del mapa: esquinas redondeadas y las chinchetas con los colores de Emprendulce (sin imágenes externas)
const Caja = styled.div`
  width: 100%;
  height: ${(p) => p.$alto}px;
  border-radius: var(--radio-l);
  overflow: hidden;
  border: 1px solid var(--color-borde);
  background: var(--color-fondo);
  z-index: 0;
  .chincheta {
    width: 30px; height: 30px; border-radius: 50% 50% 50% 0;
    background: var(--color-primario); transform: rotate(-45deg);
    border: 3px solid var(--color-blanco); box-shadow: 0 4px 10px rgba(90, 58, 46, 0.35);
  }
  .chincheta.yo { background: var(--color-secundario); border-radius: 50%; transform: none; width: 18px; height: 18px; }
  .leaflet-popup-content { font-family: var(--fuente-texto); color: var(--color-texto); margin: 12px 14px; }
  .leaflet-popup-content a.ir { color: var(--color-primario); font-weight: 600; }
  .leaflet-container:focus-visible { outline: 3px solid var(--color-primario); }
`;

// Chinchetas hechas con CSS (divIcon): la punta queda justo en el punto
const CHINCHETA = L.divIcon({ className: '', html: '<div class="chincheta"></div>', iconSize: [30, 30], iconAnchor: [15, 30], popupAnchor: [0, -28] });
const YO = L.divIcon({ className: '', html: '<div class="chincheta yo"></div>', iconSize: [18, 18], iconAnchor: [9, 9] });

/**
 * Arma el contenido del globito de una pastelería con elementos del DOM y textContent
 * (nunca HTML escrito a mano): así un nombre raro no puede meter código en la página.
 */
function globito(punto, alNavegar) {
  const div = document.createElement('div');
  const nombre = document.createElement('b');
  nombre.textContent = punto.titulo;
  div.appendChild(nombre);
  if (punto.detalle) {
    const d = document.createElement('div');
    d.textContent = punto.detalle;
    div.appendChild(d);
  }
  if (punto.enlace) {
    const a = document.createElement('a');
    a.className = 'ir';
    a.href = punto.enlace;
    a.textContent = 'Ver pastelería';
    // Se navega dentro de la web (sin recargar la página)
    a.addEventListener('click', (e) => { e.preventDefault(); alNavegar?.(punto.enlace); });
    div.appendChild(a);
  }
  return div;
}

/**
 * Mapa de OpenStreetMap con Leaflet (gratis, sin llave).
 * puntos: [{ lat, lng, titulo, detalle, enlace }]
 * yo: { lat, lng } opcional, el punto de la persona (no se guarda en ningún lado)
 * alto: alto en píxeles. alNavegar: función para ir a un enlace sin recargar.
 */
export default function MapaLeaflet({ puntos, yo, alto = 320, zoom = 14, alNavegar, titulo = 'Mapa' }) {
  const caja = useRef(null);
  const mapa = useRef(null);
  const capa = useRef(null);

  // Esta parte crea el mapa una sola vez y lo borra al salir de la página
  useEffect(() => {
    // El crédito de OpenStreetMap (obligatorio) va abajo a la izquierda, donde no lo tapa el botón de Miga
    mapa.current = L.map(caja.current, { scrollWheelZoom: false, zoomControl: true, attributionControl: false });
    L.control.attribution({ position: 'bottomleft', prefix: false }).addTo(mapa.current);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener noreferrer">OpenStreetMap</a>',
    }).addTo(mapa.current);
    capa.current = L.layerGroup().addTo(mapa.current);
    return () => { mapa.current.remove(); mapa.current = null; };
  }, []);

  // En esta parte pone las chinchetas cada vez que cambian los puntos, y encuadra para que se vean todas
  useEffect(() => {
    if (!mapa.current) return;
    capa.current.clearLayers();
    const validos = (puntos || []).filter((p) => Number.isFinite(p.lat) && Number.isFinite(p.lng));
    validos.forEach((p) => {
      L.marker([p.lat, p.lng], { icon: CHINCHETA, title: p.titulo, alt: p.titulo, keyboard: true })
        .bindPopup(globito(p, alNavegar))
        .addTo(capa.current);
    });
    if (yo && Number.isFinite(yo.lat)) {
      L.marker([yo.lat, yo.lng], { icon: YO, title: 'Tú estás aquí', alt: 'Tú estás aquí' }).addTo(capa.current);
    }
    const todos = [...validos.map((p) => [p.lat, p.lng]), ...(yo && Number.isFinite(yo.lat) ? [[yo.lat, yo.lng]] : [])];
    if (todos.length === 1) mapa.current.setView(todos[0], zoom);
    else if (todos.length > 1) mapa.current.fitBounds(todos, { padding: [40, 40], maxZoom: 15 });
    else mapa.current.setView([-33.6117, -70.5758], 12);   // sin puntos: Puente Alto
  }, [puntos, yo, zoom, alNavegar]);

  return <Caja ref={caja} $alto={alto} role="region" aria-label={titulo} />;
}
