import { Outlet } from 'react-router-dom';
import styled from 'styled-components';
import Navbar from '../Navbar/Navbar.jsx';
import Footer from '../Footer/Footer.jsx';
import BotonMiga from '../BotonMiga/BotonMiga.jsx';

const Principal = styled.main`
  max-width: var(--ancho-contenido);
  margin: 0 auto;
  padding: var(--esp-6) var(--esp-5);
  min-height: 60vh;
  @media (max-width: 720px) { padding: var(--esp-5) var(--esp-4); }
`;

// Marco de las páginas de la clienta: barra arriba, la página en el medio (<Outlet />) y pie abajo.
export default function Layout() {
  return (
    <>
      <Navbar />
      <Principal><Outlet /></Principal>
      <Footer />
      {/* Acceso rápido al chat con Miga en todas las páginas de la clienta */}
      <BotonMiga />
    </>
  );
}
