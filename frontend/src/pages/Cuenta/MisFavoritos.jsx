import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import Grilla from '../../components/Grilla/Grilla.jsx';
import TarjetaProducto from '../../components/TarjetaProducto/TarjetaProducto.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useFavoritos } from '../../hooks/useFavoritos.jsx';
import { misFavoritos } from '../../services/catalogo.js';

/*
 * Pestaña "Favoritos" de Mi cuenta: los productos que la persona guardó con el corazón.
 * - Se piden al abrir la pestaña (los más nuevos primero).
 * - Si quita un corazón aquí, el producto desaparece de la lista al tiro.
 */
export default function MisFavoritos() {
  const { ids } = useFavoritos();
  const [lista, setLista] = useState(null);
  const [error, setError] = useState(false);

  // 1. Carga los productos guardados
  const cargar = async () => {
    setError(false);
    try { setLista(await misFavoritos()); } catch { setError(true); }
  };
  useEffect(() => { cargar(); }, []);

  if (error) return <Estado texto="No pudimos cargar tus favoritos." alReintentar={cargar} />;
  if (!lista) return <Cargando texto="Buscando tus favoritos..." />;

  // 2. Solo los que siguen marcados (si quita uno, se va de la lista)
  const visibles = lista.filter((p) => ids.has(p.id));
  if (visibles.length === 0) {
    return (
      <div style={{ display: 'grid', gap: 'var(--esp-3)', justifyItems: 'center', textAlign: 'center' }}>
        <Estado texto="Todavía no tienes favoritos. Toca el corazón de un producto para guardarlo aquí." />
        <Link to="/buscar" style={{ color: 'var(--color-primario)', fontWeight: 600 }}>Ver productos</Link>
      </div>
    );
  }
  return (
    <div style={{ display: 'grid', gap: 'var(--esp-3)' }}>
      <p style={{ margin: 0, color: 'var(--color-texto-suave)' }}>{visibles.length === 1 ? '1 producto guardado' : `${visibles.length} productos guardados`}</p>
      <Grilla $min={210} $dosEnCelular>{visibles.map((p) => <TarjetaProducto key={p.id} p={p} />)}</Grilla>
    </div>
  );
}
