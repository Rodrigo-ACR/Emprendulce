import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

const Pie = styled.footer`
  background: var(--color-texto);
  color: var(--color-fondo);
  margin-top: var(--esp-7);
`;
const Contenido = styled.div`
  max-width: var(--ancho-contenido);
  margin: 0 auto;
  padding: var(--esp-6) var(--esp-5);
  display: grid;
  grid-template-columns: 2fr 1fr 1fr 1fr;
  gap: var(--esp-5);
  @media (max-width: 720px) { grid-template-columns: 1fr 1fr; > :first-child { grid-column: 1 / -1; } }
  h3 { font-family: var(--fuente-botones); font-size: var(--tam-m); margin-bottom: var(--esp-2); }
  a { display: block; opacity: 0.85; font-size: var(--tam-s); padding: 2px 0; }
  a:hover { opacity: 1; }
`;
const Marca = styled.div`
  display: flex;
  align-items: center;
  gap: var(--esp-2);
  font-family: var(--fuente-marca);
  font-size: 24px;
  color: var(--color-acento);
`;
const Redes = styled.div`
  display: flex;
  gap: var(--esp-2);
  a { display: inline-block; }
`;

// Pie de página: marca, enlaces de compra y ayuda, y redes sociales.
export default function Footer() {
  return (
    <Pie>
      <Contenido>
        <div>
          <Marca><Icono carpeta="svg-logos" nombre="logo-web-oscuro" tam={44} />Emprendulce</Marca>
          <p style={{ fontSize: 'var(--tam-s)', opacity: 0.8 }}>El marketplace de pastelerías emprendedoras de Santiago.</p>
        </div>
        <nav aria-label="Comprar">
          <h3>Comprar</h3>
          <Link to="/buscar">Categorías</Link>
          <Link to="/packs">Packs sorpresa</Link>
          <Link to="/armador">Arma tu torta</Link>
        </nav>
        <nav aria-label="Ayuda">
          <h3>Ayuda</h3>
          <Link to="/miga">Pregúntale a Miga</Link>
          <Link to="/postula">Vende con nosotros</Link>
        </nav>
        <div>
          <h3>Síguenos</h3>
          <Redes>
            {['instagram', 'tiktok', 'facebook', 'whatsapp'].map((r) => (
              <a key={r} href="#" aria-label={r}><Icono carpeta="svg-redes" nombre={r} tam={28} /></a>
            ))}
          </Redes>
        </div>
      </Contenido>
    </Pie>
  );
}
