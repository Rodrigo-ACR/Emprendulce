import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import Modal from '../../components/Modal/Modal.jsx';
import { useCarrito } from '../../hooks/useCarrito.jsx';
import styled from 'styled-components';
import Icono from '../../components/Icono/Icono.jsx';
import Estrellas from '../../components/Estrellas/Estrellas.jsx';
import Verificado from '../../components/Verificado/Verificado.jsx';
import Boton from '../../components/Boton/Boton.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { productoPorDireccion } from '../../services/catalogo.js';
import { pesos } from '../../utils/formato.js';
import ResenasProducto from '../../components/ResenasProducto/ResenasProducto.jsx';
import GaleriaFotos from '../../components/GaleriaFotos/GaleriaFotos.jsx';
import MasDeLaPasteleria from './MasDeLaPasteleria.jsx';
import ProductosSimilares from './ProductosSimilares.jsx';
import AvisoPasteleria from '../../components/AvisoPasteleria/AvisoPasteleria.jsx';
import BotonFavorito from '../../components/BotonFavorito/BotonFavorito.jsx';

const Marco = styled.div`
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--esp-6);
  @media (max-width: 860px) { grid-template-columns: 1fr; gap: var(--esp-4); }
`;
const Foto = styled.div`
  aspect-ratio: 1;
  border-radius: var(--radio-xl);
  background: linear-gradient(135deg, #fbe3e9, var(--color-fondo));
  display: grid;
  place-items: center;
  overflow: hidden;
`;
const Info = styled.div`
  display: grid;
  gap: var(--esp-3);
  align-content: start;
  h1 { font-size: var(--tam-xxl); }
  .pa { display: flex; gap: var(--esp-2); align-items: center; flex-wrap: wrap; font-weight: 600; }
  .chips { display: flex; gap: var(--esp-2); flex-wrap: wrap; }
  .precio { font-family: var(--fuente-botones); font-size: 36px; font-weight: 700; }
  h2 { font-family: var(--fuente-botones); font-size: var(--tam-m); margin-top: var(--esp-2); }
  @media (max-width: 860px) { h1 { font-size: 30px; } }
`;
const Tamanos = styled.div`
  display: flex;
  gap: var(--esp-2);
  flex-wrap: wrap;
  button {
    border: 2px solid var(--color-borde); background: var(--color-blanco); border-radius: var(--radio-m);
    padding: var(--esp-2) var(--esp-3); text-align: left; font-size: var(--tam-s);
  }
  button[aria-pressed='true'] { border-color: var(--color-primario); background: #fff5f7; }
  b { display: block; font-family: var(--fuente-botones); font-size: var(--tam-m); }
`;

// Secciones de abajo (opiniones, más de la pastelería y similares), con el mismo estilo de títulos de la portada
const Seccion = styled.section`
  margin-top: var(--esp-7);
  .titulo { display: flex; justify-content: space-between; align-items: end; margin-bottom: var(--esp-4); gap: var(--esp-3); }
  h2 { font-size: var(--tam-xl); }
  .ver { color: var(--color-primario); font-weight: 600; white-space: nowrap; }
`;

export default function Producto() {
  // La dirección trae el nombre corto de la pastelería y del producto: /p/dona-rosa/galletas-de-avena
  const { slug, producto } = useParams();
  const { datos: p, error, cargando, recargar } = useDatos(() => productoPorDireccion(slug, producto), [slug, producto]);
  const [elegido, setElegido] = useState(0);   // tamaño elegido (posición en la lista)
  const [aviso, setAviso] = useState('');
  const [cantidad, setCantidad] = useState(1);
  const [texto, setTexto] = useState('');          // texto para escribir en la torta (si es personalizable)
  const [conflicto, setConflicto] = useState(null); // nombre de la otra pastelería que ya está en el carrito
  const { agregar } = useCarrito();

  if (cargando) return <Cargando />;
  if (error?.estado === 404 || error?.estado === 400) return <Estado texto="Ese producto no existe o ya no está disponible." />;
  if (error) return <Estado texto="No pudimos cargar el producto." alReintentar={recargar} />;

  const tam = p.tamanos[elegido];
  // Arma el producto para el carrito (el precio es solo para mostrar; el servidor usa el de la base)
  const item = { tamanoId: tam.id, productoId: p.id, nombre: p.nombre, tamano: tam.nombre, precio: tam.precio, cantidad,
    icono: p.categoria.icono, diasAnticipo: p.diasAnticipo, textoTorta: texto.trim() || null };
  // Agrega; si el carrito es de otra pastelería, pregunta antes de vaciarlo
  const alAgregar = (forzar = false) => {
    const r = agregar(item, { slug: p.pasteleria.slug, nombre: p.pasteleria.nombre }, forzar);
    if (r.conflicto) { setConflicto(r.conflicto); return; }
    setConflicto(null);
    setAviso('ok');
  };
  return (
    <>
    <Marco>
      {/* Galería: hasta 5 fotos (la principal primero). Sin fotos, el dibujo de la categoría */}
      <GaleriaFotos fotos={p.fotos?.length ? p.fotos : (p.foto ? [p.foto] : [])} alt={p.nombre}
        Respaldo={() => <Foto><Icono carpeta="svg-categorias" nombre={p.categoria.icono} tam={240} /></Foto>} />
      <Info>
        <Link to={`/buscar?categoria=${p.categoria.slug}`} style={{ color: 'var(--color-primario)', fontWeight: 600 }}>{p.categoria.nombre}</Link>
        <div style={{ display: 'flex', alignItems: 'center', gap: 12, justifyContent: 'space-between' }}>
          <h1>{p.nombre}</h1>
          <BotonFavorito id={p.id} nombre={p.nombre} tam={24} />
        </div>
        <Link className="pa" to={`/p/${p.pasteleria.slug}`}>
          <Icono nombre="tienda" tam={20} />{p.pasteleria.nombre}{p.pasteleria.verificada && <Verificado />}
        </Link>
        <Estrellas promedio={p.pasteleria.promedio} total={p.pasteleria.totalResenas} id="det" />
        {/* Si la pastelería está pausada o cierra pronto, se avisa antes de elegir */}
        <AvisoPasteleria disponibilidad={p.disponibilidad} />
        <div className="chips">
          {p.vegano && <Chip tipo="vegano">Vegano</Chip>}
          {p.sinGluten && <Chip tipo="aviso">Sin gluten</Chip>}
          {p.personalizable && <Chip>Se puede personalizar</Chip>}
          {p.diasAnticipo > 0 && <Chip>Pedir con {p.diasAnticipo} días de anticipación</Chip>}
        </div>
        {p.descripcion && <p style={{ margin: 0 }}>{p.descripcion}</p>}

        <h2>Tamaño</h2>
        <Tamanos role="group" aria-label="Tamaño">
          {p.tamanos.map((t, i) => (
            <button key={t.id} type="button" aria-pressed={i === elegido} onClick={() => setElegido(i)}>
              {t.nombre}<b>{pesos(t.precio)}</b>
            </button>
          ))}
        </Tamanos>

        <h2>Alérgenos</h2>
        <div className="chips">
          {p.alergenos.length === 0 ? <span style={{ fontSize: 14 }}>La pastelería no declaró alérgenos.</span> :
            p.alergenos.map((a) => <Chip key={a.id} tipo="aviso"><Icono nombre="alerta" tam={14} />{a.nombre}</Chip>)}
        </div>

        {p.personalizable && (
          <label style={{ display: 'grid', gap: 4, fontWeight: 600, fontSize: 14 }}>Texto para la torta (opcional)
            <input value={texto} onChange={(e) => setTexto(e.target.value)} maxLength={60} placeholder='Ej: Feliz cumple Tomi'
              style={{ height: 44, border: '1.5px solid var(--color-borde)', borderRadius: 12, padding: '0 12px', background: 'var(--color-fondo)', fontWeight: 400 }} />
          </label>
        )}
        <div style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
          <div className="precio">{pesos(tam.precio * cantidad)}</div>
          <label style={{ display: 'flex', gap: 8, alignItems: 'center', fontSize: 14 }}>Cantidad
            <select value={cantidad} onChange={(e) => setCantidad(Number(e.target.value))} style={{ height: 40, borderRadius: 10, border: '1.5px solid var(--color-borde)', padding: '0 8px' }}>
              {Array.from({ length: 10 }, (_, i) => i + 1).map((n) => <option key={n}>{n}</option>)}
            </select>
          </label>
        </div>
        {/* Pausada: no se puede agregar (el servidor igual lo rechaza al pagar) */}
        <Boton grande onClick={() => alAgregar()} disabled={!!p.disponibilidad?.pausada}>
          <Icono nombre="carrito" tam={20} />{p.disponibilidad?.pausada ? 'No disponible por ahora' : 'Agregar al carrito'}
        </Boton>
        {p.personalizable && <Boton grande variante="contorno" as={Link} to="/armador">Armar a mi gusto</Boton>}
        {aviso === 'ok' && <p role="status" style={{ margin: 0 }}>Agregado al carrito. <Link to="/carrito" style={{ color: 'var(--color-primario)', fontWeight: 600 }}>Ver carrito</Link></p>}

        {/* El carrito es de una sola pastelería */}
        <Modal abierto={!!conflicto} alCerrar={() => setConflicto(null)} titulo="Carrito de otra pastelería">
          <div style={{ textAlign: 'center', display: 'grid', gap: 12 }}>
            <h2 style={{ fontSize: 22 }}>Tu carrito tiene productos de {conflicto}</h2>
            <p style={{ margin: 0, color: 'var(--color-texto-suave)' }}>Cada pedido es de una sola pastelería. ¿Vaciamos el carrito y agregamos este?</p>
            <Boton ancho onClick={() => alAgregar(true)}>Vaciar y agregar</Boton>
            <Boton variante="texto" onClick={() => setConflicto(null)}>Mejor no</Boton>
          </div>
        </Modal>
      </Info>
    </Marco>

    {/* Opiniones de este producto */}
    <Seccion aria-labelledby="t-opiniones">
      <div className="titulo"><h2 id="t-opiniones">Opiniones</h2></div>
      <ResenasProducto r={p.resenas} />
    </Seccion>

    {/* Carrusel con más de la misma pastelería, y abajo los parecidos de otras pastelerías */}
    <MasDeLaPasteleria key={`mas-${p.id}`} p={p} Seccion={Seccion} />
    <ProductosSimilares p={p} Seccion={Seccion} />
    </>
  );
}
