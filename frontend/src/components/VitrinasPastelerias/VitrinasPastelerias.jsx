import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';
import FilaDeslizable from '../FilaDeslizable/FilaDeslizable.jsx';
import Imagen from '../Imagen/Imagen.jsx';
import Estrellas from '../Estrellas/Estrellas.jsx';
import Verificado from '../Verificado/Verificado.jsx';
import { pesos } from '../../utils/formato.js';
import { enlacePasteleria, enlaceProducto } from '../../utils/enlaces.js';

/*
 * Tarjetas de la sección "Productos y pastelerías" de la portada.
 * Cada tarjeta es una pastelería: foto chica, nombre, estrellas y dirección arriba; sus productos abajo.
 * La fila que se desliza (de borde a borde, con flechas y puntitos) la arma FilaDeslizable.
 */
const Tarjeta = styled.article`
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: 28px;
  padding: var(--esp-5);
  display: grid;
  gap: var(--esp-4);
  position: relative;

  /* La pastelería del momento va con borde rosado y una sombra suave */
  &.momento { border: 2px solid var(--color-primario); box-shadow: var(--sombra-destacada); }

  /* Arriba: foto chica, nombre y datos */
  .cabeza { display: grid; grid-template-columns: 72px 1fr auto; gap: var(--esp-3); align-items: center; }
  .logo {
    width: 72px; height: 72px; border-radius: 18px; overflow: hidden;
    background: linear-gradient(135deg, #fbe3e9, var(--color-fondo));
    display: grid; place-items: center;
  }
  .logo img.real { width: 100%; height: 100%; object-fit: cover; }
  .datos { display: grid; gap: 2px; min-width: 0; }
  .insignia {
    display: inline-flex; align-items: center; gap: 4px; width: fit-content;
    background: var(--color-portada); color: var(--color-primario);
    font-weight: 700; font-size: var(--tam-xs); padding: 2px 10px; border-radius: 999px;
  }
  h3 { font-size: var(--tam-l); display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
  h3 a:hover { color: var(--color-primario); }
  .direccion { display: flex; align-items: center; gap: 4px; color: var(--color-texto-suave); font-size: var(--tam-s); }
  .direccion span { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

  /* Abajo: los productos */
  .productos { display: grid; grid-template-columns: repeat(3, 1fr); gap: var(--esp-3); align-items: start; }
  .producto { display: grid; gap: 6px; border-radius: var(--radio-l); }
  .producto .foto {
    aspect-ratio: 1; border-radius: var(--radio-l); overflow: hidden;
    background: linear-gradient(135deg, #fbe3e9, var(--color-fondo)); display: grid; place-items: center;
    transition: transform 0.15s;
  }
  .producto .foto img.real { width: 100%; height: 100%; object-fit: cover; }   /* foto real: llena el cuadro */
  .producto .foto img:not(.real) { width: 50%; height: auto; }              /* dibujo de la categoría: chico */
  .producto:hover .foto { transform: translateY(-3px); }
  .producto strong { font-size: var(--tam-s); line-height: 1.25; }
  .producto .precio { font-family: var(--fuente-botones); font-weight: 700; color: var(--color-texto); font-size: var(--tam-s); }
  .producto .precio small { font-weight: 400; color: var(--color-texto-suave); }

  /* La flecha grande para ir a la pastelería */
  .ir {
    width: 52px; height: 52px; border-radius: 50%;
    background: var(--color-primario); display: grid; place-items: center;
    transition: transform 0.15s;
  }
  .ir img { filter: brightness(0) invert(1); }
  .ir:hover { transform: translateX(3px); }
  .mas { font-size: var(--tam-s); color: var(--color-primario); font-weight: 600; justify-self: end; }
  .mas.solo-celular { display: none; }

  @media (max-width: 720px) {
    padding: var(--esp-4);
    border-radius: 22px;
    .cabeza { grid-template-columns: 56px 1fr; align-items: start; }
    .logo { width: 56px; height: 56px; border-radius: 14px; }
    .ir { display: none; }                         /* en celular se usa el enlace de abajo */
    .mas.solo-celular { display: block; }
    h3 { font-size: var(--tam-m); }
    .direccion { align-items: start; }
    .direccion span { white-space: normal; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; }
    .productos { gap: var(--esp-2); }
    .producto strong { font-size: var(--tam-xs); }
  }
`;

/** Dirección con comuna y distancia, por ejemplo: "Av. Concha y Toro 1234, Puente Alto - a 2,3 km". */
function textoDireccion(v) {
  const lugar = [v.direccion, v.comuna].filter(Boolean).join(', ');
  return v.distanciaKm != null ? `${lugar} - a ${String(v.distanciaKm).replace('.', ',')} km` : lugar;
}

/** Una tarjeta: la pastelería con hasta 3 productos. */
function TarjetaVitrina({ v }) {
  const enlace = enlacePasteleria(v.slug);
  return (
    <Tarjeta className={v.delMomento ? 'momento' : ''} aria-label={v.delMomento ? `${v.nombre}, pastelería del momento` : v.nombre}>
      <div className="cabeza">
        <Link to={enlace} className="logo" tabIndex={-1} aria-hidden="true">
          {v.foto ? <Imagen className="real" src={v.foto} alt="" /> : <Icono nombre="tienda" tam={34} />}
        </Link>
        <div className="datos">
          {v.delMomento && <span className="insignia"><Icono nombre="medalla-oro" tam={14} />Pastelería del momento</span>}
          <h3><Link to={enlace}>{v.nombre}</Link>{v.verificada && <Verificado />}</h3>
          <Estrellas promedio={v.promedio} total={v.totalResenas} id={`v-${v.slug}`} />
          <div className="direccion" title={textoDireccion(v)}>
            <Icono nombre="ubicacion" tam={16} />
            <span>{textoDireccion(v)}</span>
          </div>
        </div>
        <Link to={enlace} className="ir" aria-label={`Ver todo lo de ${v.nombre}`}>
          <Icono carpeta="svg-flechas" nombre="derecha" tam={22} />
        </Link>
      </div>

      <div className="productos">
        {v.productos.map((p) => (
          <Link key={p.id} to={enlaceProducto(p)} className="producto">
            <div className="foto">
              {/* Sin foto todavía: el dibujo de su categoría */}
              {p.foto ? <Imagen className="real" src={p.foto} alt="" /> : <Icono carpeta="svg-categorias" nombre={p.icono} tam={64} />}
            </div>
            <strong>{p.nombre}</strong>
            <span className="precio"><small>desde </small>{pesos(p.precioDesde)}</span>
          </Link>
        ))}
      </div>
      {/* Enlace de abajo: "ver sus N productos" si tiene más; en celular siempre aparece (ahí no está la flecha redonda) */}
      {v.totalProductos > v.productos.length
        ? <Link to={enlace} className="mas">Ver sus {v.totalProductos} productos</Link>
        : <Link to={enlace} className="mas solo-celular">Ver pastelería</Link>}
    </Tarjeta>
  );
}

/**
 * Sección "Productos y pastelerías" de la portada.
 * - vitrinas: lista que entrega el catálogo (la del momento viene primero).
 */
export default function VitrinasPastelerias({ vitrinas }) {
  if (!vitrinas?.length) return null;
  return (
    <FilaDeslizable etiqueta="Pastelerías y sus productos" ancho="min(820px, 78%)" anchoCelular="88%">
      {vitrinas.map((v) => <TarjetaVitrina key={v.slug} v={v} />)}
    </FilaDeslizable>
  );
}
