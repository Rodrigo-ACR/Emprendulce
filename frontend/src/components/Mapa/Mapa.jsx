import { lazy, Suspense } from 'react';
import styled from 'styled-components';

// Leaflet pesa: se descarga aparte, solo en las páginas que muestran un mapa
const MapaLeaflet = lazy(() => import('./MapaLeaflet.jsx'));

const Espera = styled.div`
  height: ${(p) => p.$alto}px;
  border-radius: var(--radio-l);
  background: var(--color-borde);
  opacity: 0.5;
`;

// Mapa de OpenStreetMap. Mientras se descarga, muestra un recuadro suave del mismo alto.
export default function Mapa(props) {
  const alto = props.alto || 320;
  return (
    <Suspense fallback={<Espera $alto={alto} aria-hidden="true" />}>
      <MapaLeaflet {...props} />
    </Suspense>
  );
}
