import { useEffect, useState } from 'react';
import Grilla from '../../components/Grilla/Grilla.jsx';
import TarjetaProducto from '../../components/TarjetaProducto/TarjetaProducto.jsx';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import { productosSimilares } from '../../services/catalogo.js';

const POR_PAGINA = 4;

/**
 * Productos parecidos (misma categoría, de otras pastelerías), como "Los favoritos del barrio".
 * Parte con 4 y el botón "Ver más" (con la flecha hacia abajo) trae 4 más cada vez, hasta que no quedan.
 * - p: el producto que se está viendo.
 */
export default function ProductosSimilares({ p, Seccion }) {
  const [lista, setLista] = useState([]);
  const [pagina, setPagina] = useState(0);
  const [hayMas, setHayMas] = useState(false);
  const [cargando, setCargando] = useState(false);
  const [error, setError] = useState(false);

  // Esta parte trae una página y la suma a la lista (la página 0 parte de cero)
  const traer = async (n) => {
    setCargando(true); setError(false);
    try {
      const r = await productosSimilares(p.id, n, POR_PAGINA);
      setLista((antes) => (n === 0 ? r.productos : [...antes, ...r.productos]));
      setHayMas(r.hayMas);
      setPagina(n);
    } catch {
      setError(true);
    } finally {
      setCargando(false);
    }
  };

  // Al cambiar de producto, parte de nuevo desde la primera página
  useEffect(() => { traer(0); }, [p.id]); // eslint-disable-line react-hooks/exhaustive-deps

  if (!lista.length && !error) return null;
  return (
    <Seccion aria-labelledby="t-similares">
      <div className="titulo"><h2 id="t-similares">Productos similares</h2></div>
      <Grilla $min={230} $dosEnCelular>{lista.map((x) => <TarjetaProducto key={x.id} p={x} />)}</Grilla>
      {error && <p role="status" style={{ color: 'var(--color-error)' }}>No pudimos cargar más productos.</p>}
      {(hayMas || error) && (
        <div style={{ display: 'flex', justifyContent: 'center', marginTop: 'var(--esp-4)' }}>
          <Boton variante="contorno" onClick={() => traer(error ? pagina : pagina + 1)} disabled={cargando} aria-label="Ver más productos similares">
            {cargando ? 'Cargando...' : 'Ver más'} <Icono carpeta="svg-flechas" nombre="abajo" tam={18} />
          </Boton>
        </div>
      )}
    </Seccion>
  );
}
