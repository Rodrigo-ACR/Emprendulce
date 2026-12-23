import { Link, useNavigate } from 'react-router-dom';
import styled from 'styled-components';
import Icono from '../../components/Icono/Icono.jsx';
import BannerCarrusel from '../../components/BannerCarrusel/BannerCarrusel.jsx';
import VitrinasPastelerias from '../../components/VitrinasPastelerias/VitrinasPastelerias.jsx';
import FilaDeslizable from '../../components/FilaDeslizable/FilaDeslizable.jsx';
import Boton from '../../components/Boton/Boton.jsx';
import Grilla from '../../components/Grilla/Grilla.jsx';
import TarjetaProducto from '../../components/TarjetaProducto/TarjetaProducto.jsx';
import TarjetaPasteleria from '../../components/TarjetaPasteleria/TarjetaPasteleria.jsx';
import TarjetaPack from '../../components/TarjetaPack/TarjetaPack.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { portada } from '../../services/bff.js';
import { pastelerias as pasteleriasCerca } from '../../services/catalogo.js';
import CarruselPastelerias from '../../components/CarruselPastelerias/CarruselPastelerias.jsx';
import CintaInfinita from '../../components/CintaInfinita/CintaInfinita.jsx';
import Mapa from '../../components/Mapa/Mapa.jsx';
import { enlacePasteleria } from '../../utils/enlaces.js';
import { useState, useCallback, useMemo } from 'react';

const Seccion = styled.section`
  margin-top: var(--esp-7);
  .titulo { display: flex; justify-content: space-between; align-items: end; margin-bottom: var(--esp-4); gap: var(--esp-3); }
  h2 { font-size: var(--tam-xl); }
  .ver { color: var(--color-primario); font-weight: 600; white-space: nowrap; }
`;
// Tarjeta de categoría (va dentro de la cinta infinita)
const Categoria = styled(Link)`
  display: grid; justify-items: center; gap: 6px; padding: var(--esp-3) var(--esp-4);
  background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l);
  font-family: var(--fuente-botones); font-weight: 600; min-width: 120px;
  transition: border-color 0.2s, transform 0.2s;
  &:hover, &:focus-visible { border-color: var(--color-primario); transform: translateY(-2px); }
`;

export default function Inicio() {
  const ir = useNavigate();
  // Cuatro cargas independientes: si una falla, las otras se muestran igual
  // Una sola llamada al BFF trae toda la portada (categorías, destacados, packs y pastelerías)
  const inicio = useDatos(() => portada(), []);
  const d = inicio.datos || {};
  const cats = { datos: d.categorias };
  const packs = { datos: d.packs };
  const tiendas = { datos: d.pastelerias };
  // Mapa: al principio todas las pastelerías; con "Usar mi ubicación", las de 10 km a la redonda
  const [cerca, setCerca] = useState(null);       // { yo: {lat, lng}, lista: [...] }
  const [ubicando, setUbicando] = useState('');   // mensaje mientras busca o si falla
  const navegar = useCallback((ruta) => ir(ruta), [ir]);

  // Pide la ubicación al navegador (solo si la persona aprieta el botón) y busca las cercanas.
  // La ubicación no se guarda: solo se usa para esta búsqueda.
  const usarUbicacion = () => {
    if (!navigator.geolocation) { setUbicando('Tu navegador no permite compartir la ubicación.'); return; }
    setUbicando('Buscando dónde estás...');
    navigator.geolocation.getCurrentPosition(async (pos) => {
      const yo = { lat: pos.coords.latitude, lng: pos.coords.longitude };
      try {
        const lista = await pasteleriasCerca({ lat: yo.lat, lng: yo.lng, km: 10 });
        setCerca({ yo, lista });
        setUbicando(lista.length ? '' : 'No hay pastelerías a menos de 10 km. Te mostramos todas.');
      } catch {
        setUbicando('No pudimos buscar las pastelerías cercanas.');
      }
    }, () => setUbicando('No pudimos ver tu ubicación. Revisa el permiso del navegador.'), { timeout: 10000, maximumAge: 300000 });
  };

  // Se calculan solo cuando cambia la lista: si no, el mapa se volvería a centrar mientras alguien lo mueve
  const listaMapa = useMemo(() => (cerca?.lista?.length ? cerca.lista : (d.pastelerias || [])), [cerca, d.pastelerias]);
  const puntosMapa = useMemo(() => listaMapa.map((p) => ({
    lat: p.lat, lng: p.lng, titulo: p.nombre, enlace: enlacePasteleria(p.slug),
    detalle: p.distanciaKm != null ? `${p.comuna}, a ${p.distanciaKm} km` : p.comuna,
  })), [listaMapa]);

  const destacados = {
    datos: d.destacados,
    cargando: inicio.cargando,
    // Si falló todo, o justo los destacados, se ofrece reintentar
    error: inicio.error || (inicio.datos && !d.destacados ? true : null),
    recargar: inicio.recargar,
  };

  return (
    <>
      {/* Banners de arriba: los que activó el admin, en su orden (principal, pastelería del momento y propios) */}
      <BannerCarrusel banners={d.banners?.length ? d.banners : [{ id: 'principal', tipo: 'principal', foto: d.portada?.foto, ajuste: d.portada?.ajuste }]}
        momento={d.vitrinas?.find((v) => v.delMomento)}>
        <h1>Lo más rico de tu barrio, <em>hecho a mano</em></h1>
        <p>Tortas, kuchenes y galletas de pastelerías chicas y emprendedores de tu comuna. Lo que sobra hoy, a mitad de precio.</p>
        <div className="botones">
          <Boton grande onClick={() => ir('/buscar')}>Ver productos</Boton>
          <Boton grande variante="contorno" onClick={() => ir('/packs')}>Packs sorpresa</Boton>
        </div>
      </BannerCarrusel>

      {/* Categorías: cada una lleva al buscador filtrado */}
      <Seccion aria-labelledby="t-cat">
        <div className="titulo"><h2 id="t-cat">Categorías</h2></div>
        {/* Infinita como el carrusel de pastelerías: se mueve sola y se detiene con el mouse o el teclado */}
        <CintaInfinita items={cats.datos} clave={(c) => c.slug} etiqueta="Categorías" minimo={10} segundosPorItem={3} espacio="var(--esp-3)"
          dibujar={(c, copia) => (
            <Categoria to={`/buscar?categoria=${c.slug}`} tabIndex={copia ? -1 : undefined}>
              <Icono carpeta="svg-categorias" nombre={c.icono} tam={48} />{c.nombre}
            </Categoria>
          )} />
      </Seccion>

      {/* Carrusel de pastelerías: se mueve solo y se detiene con el mouse o el teclado */}
      {tiendas.datos?.length > 0 && (
        <Seccion aria-labelledby="t-carrusel">
          <div className="titulo"><h2 id="t-carrusel">Conoce a las pastelerías</h2></div>
          <CarruselPastelerias pastelerias={tiendas.datos} />
        </Seccion>
      )}

      {/* Productos y pastelerías: una tarjeta por pastelería con sus productos, la "del momento" primero */}
      {d.vitrinas?.length > 0 && (
        <Seccion aria-labelledby="t-vitrinas">
          <div className="titulo">
            <h2 id="t-vitrinas">Productos y pastelerías</h2>
            <Link className="ver" to="/buscar">Ver todo</Link>
          </div>
          <VitrinasPastelerias vitrinas={d.vitrinas} />
        </Seccion>
      )}

      {/* Packs Merma Cero cerca (si no hay, la sección no aparece) */}
      {packs.datos?.length > 0 && (
        <Seccion aria-labelledby="t-packs">
          <div className="titulo"><h2 id="t-packs">Packs sorpresa cerca de ti</h2><Link className="ver" to="/packs">Ver todos</Link></div>
          <Grilla $min={260}>{packs.datos.slice(0, 3).map((k) => <TarjetaPack key={k.id} k={k} />)}</Grilla>
        </Seccion>
      )}

      {/* Los mejor evaluados */}
      <Seccion aria-labelledby="t-dest">
        <div className="titulo"><h2 id="t-dest">Los favoritos del barrio</h2><Link className="ver" to="/buscar?orden=estrellas">Ver más</Link></div>
        {destacados.cargando && <Cargando texto="Buscando lo más rico..." />}
        {destacados.error && <Estado texto="No pudimos cargar los productos." alReintentar={destacados.recargar} />}
        {destacados.datos && <Grilla $dosEnCelular>{destacados.datos.productos.map((p) => <TarjetaProducto key={p.id} p={p} />)}</Grilla>}
      </Seccion>

      {/* Mapa de pastelerías (OpenStreetMap). La ubicación se pide solo si la persona aprieta el botón */}
      <Seccion aria-labelledby="t-mapa">
        <div className="titulo">
          <h2 id="t-mapa">{cerca?.lista?.length ? 'Pastelerías cerca de ti' : 'Pastelerías en el mapa'}</h2>
          <Boton variante="contorno" onClick={usarUbicacion}><Icono nombre="ubicacion" tam={18} />Usar mi ubicación</Boton>
        </div>
        {ubicando && <p role="status" style={{ marginTop: 0, color: 'var(--color-texto-suave)' }}>{ubicando}</p>}
        <Mapa puntos={puntosMapa} yo={cerca?.yo} alto={380} alNavegar={navegar} titulo="Mapa de pastelerías" />
        {/* Pastelerías del mapa en un carrusel doble: dos filas, tres columnas a la vista en PC y una en celular */}
        <div style={{ marginTop: 'var(--esp-4)' }}>
          <FilaDeslizable etiqueta="Pastelerías del mapa" filas={2} ancho="calc((100% - 2 * var(--esp-4)) / 3)" anchoCelular="88%">
            {listaMapa.map((p) => <TarjetaPasteleria key={p.slug} p={p} />)}
          </FilaDeslizable>
        </div>
      </Seccion>
    </>
  );
}
