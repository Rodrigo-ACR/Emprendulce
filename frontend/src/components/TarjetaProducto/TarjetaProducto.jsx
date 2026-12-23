import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import Imagen from '../Imagen/Imagen.jsx';
import Estrellas from '../Estrellas/Estrellas.jsx';
import Verificado from '../Verificado/Verificado.jsx';
import Chip from '../Chip/Chip.jsx';
import { pesos } from '../../utils/formato.js';
import { enlaceProducto } from '../../utils/enlaces.js';
import BotonFavorito from '../BotonFavorito/BotonFavorito.jsx';

// Caja de la tarjeta: el corazón va encima, afuera del enlace (un botón no puede ir dentro de un enlace)
const Caja = styled.div`
  position: relative;
  display: flex;
  flex-direction: column;
  .corazon { position: absolute; top: 8px; right: 8px; z-index: 1; }
  > a { flex: 1; }
`;

// Tarjeta de un producto en la portada, el buscador y el perfil.
const Tarjeta = styled(Link)`
  container-type: inline-size;   /* así la tarjeta se acomoda según SU ancho (angosta en la grilla de 2 del celular) */
  display: flex;
  flex-direction: column;
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-l);
  overflow: hidden;
  transition: transform 0.15s, box-shadow 0.15s;
  &:hover { transform: translateY(-3px); box-shadow: var(--sombra); }
`;
const Foto = styled.div`
  aspect-ratio: 4 / 3;
  background: linear-gradient(135deg, #fbe3e9, var(--color-fondo));
  display: grid;
  place-items: center;
  position: relative;
  .chips { position: absolute; top: 8px; left: 8px; display: flex; gap: 4px; }
`;
const Cuerpo = styled.div`
  padding: var(--esp-3) var(--esp-4) var(--esp-4);
  display: grid;
  gap: 4px;
  h3 { font-size: var(--tam-m); }
  .pa { font-size: var(--tam-s); color: var(--color-texto-suave); display: flex; gap: 6px; align-items: center; flex-wrap: wrap; }
  .pie { display: flex; justify-content: space-between; align-items: end; margin-top: 4px; }
  .precio { font-family: var(--fuente-botones); font-weight: 700; font-size: var(--tam-l); }
  .desde { font-size: var(--tam-xs); color: var(--color-texto-suave); display: block; }

  /* Tarjeta angosta (2 por fila en celular): letras un poco más chicas y el precio debajo de las estrellas */
  @container (max-width: 200px) {
    > div:last-child { padding: var(--esp-2) var(--esp-3) var(--esp-3); }   /* el cuerpo de la tarjeta */
    h3 { font-size: var(--tam-s); line-height: 1.25; }
    .pa { font-size: var(--tam-xs); }
    .pie { flex-direction: column; align-items: flex-start; gap: 2px; }
    .pie > div { text-align: left !important; }
    .precio { font-size: var(--tam-m); }
  }
`;

export default function TarjetaProducto({ p }) {
  return (
    <Caja>
    <BotonFavorito id={p.id} nombre={p.nombre} tam={18} className="corazon" />
    <Tarjeta to={enlaceProducto(p)}>
      <Foto>
        {/* Si no tiene foto todavía, se muestra el dibujo de su categoría */}
        {p.foto ? <Imagen src={p.foto} alt={p.nombre} /> : <Icono carpeta="svg-categorias" nombre={p.icono} tam={96} />}
        <div className="chips">
          {p.vegano && <Chip tipo="vegano">Vegano</Chip>}
          {p.sinGluten && <Chip tipo="aviso">Sin gluten</Chip>}
        </div>
      </Foto>
      <Cuerpo>
        <h3>{p.nombre}</h3>
        <div className="pa">
          {p.pasteleria.nombre}
          {p.pasteleria.verificada && <Verificado />}
          {p.distanciaKm != null && <span>a {String(p.distanciaKm).replace('.', ',')} km</span>}
        </div>
        <div className="pie">
          <Estrellas promedio={p.pasteleria.promedio} total={p.pasteleria.totalResenas} id={`t-${p.id}`} />
          <div style={{ textAlign: 'right' }}>
            <span className="desde">desde</span>
            <span className="precio">{pesos(p.precioDesde)}</span>
          </div>
        </div>
      </Cuerpo>
    </Tarjeta>
    </Caja>
  );
}
