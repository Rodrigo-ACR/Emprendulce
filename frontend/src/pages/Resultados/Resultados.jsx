import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import styled from 'styled-components';
import Grilla from '../../components/Grilla/Grilla.jsx';
import TarjetaProducto from '../../components/TarjetaProducto/TarjetaProducto.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import Boton from '../../components/Boton/Boton.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { categorias, buscarProductos } from '../../services/catalogo.js';

const Marco = styled.div`
  display: grid;
  grid-template-columns: 250px 1fr;
  gap: var(--esp-5);
  align-items: start;
  @media (max-width: 860px) { grid-template-columns: 1fr; }
`;
const Filtros = styled.aside`
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-l);
  padding: var(--esp-4);
  display: grid;
  gap: var(--esp-4);
  position: sticky;
  top: calc(var(--alto-barra) + var(--esp-4));
  h3 { font-family: var(--fuente-botones); font-size: var(--tam-m); margin-bottom: var(--esp-2); }
  label { display: flex; gap: var(--esp-2); align-items: center; font-size: var(--tam-s); padding: 2px 0; cursor: pointer; }
  input[type='radio'], input[type='checkbox'] { accent-color: var(--color-primario); }
  select, input[type='number'] { width: 100%; height: 40px; border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: 0 var(--esp-2); background: var(--color-fondo); }
  @media (max-width: 860px) { position: static; }
`;
const Cabecera = styled.div`
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--esp-3);
  margin-bottom: var(--esp-4);
  flex-wrap: wrap;
  h1 { font-size: var(--tam-xl); }
  .activos { display: flex; gap: var(--esp-2); flex-wrap: wrap; }
`;

const ORDENES = [
  ['', 'Recomendados'], ['estrellas', 'Mejor evaluados'], ['precio_asc', 'Menor precio'], ['precio_desc', 'Mayor precio'],
];

export default function Resultados() {
  // Los filtros viven en la dirección (?q=torta&vegano=true): se pueden compartir y el botón Atrás funciona
  const [params, setParams] = useSearchParams();
  const filtros = {
    q: params.get('q') || '', categoria: params.get('categoria') || '', vegano: params.get('vegano') === 'true',
    sinGluten: params.get('sinGluten') === 'true', precioMax: params.get('precioMax') || '', orden: params.get('orden') || '',
  };
  const [paginas, setPaginas] = useState(1); // "Ver más" suma páginas
  const clave = params.toString();

  const cats = useDatos(() => categorias(), []);
  const res = useDatos(() => buscarProductos({ ...filtros, tamano: 12 * paginas }), [clave, paginas]);

  // Cambia un filtro en la dirección y vuelve a la primera página
  const poner = (k, v) => {
    const n = new URLSearchParams(params);
    if (v === '' || v === false) n.delete(k); else n.set(k, v);
    setParams(n);
    setPaginas(1);
  };
  const nombreCat = cats.datos?.find((c) => c.slug === filtros.categoria)?.nombre;

  return (
    <Marco>
      <Filtros aria-label="Filtros">
        <div>
          <h3>Categoría</h3>
          <label><input type="radio" name="cat" checked={!filtros.categoria} onChange={() => poner('categoria', '')} />Todas</label>
          {(cats.datos || []).map((c) => (
            <label key={c.id}><input type="radio" name="cat" checked={filtros.categoria === c.slug} onChange={() => poner('categoria', c.slug)} />{c.nombre}</label>
          ))}
        </div>
        <div>
          <h3>Necesidades</h3>
          <label><input type="checkbox" checked={filtros.vegano} onChange={(e) => poner('vegano', e.target.checked ? 'true' : '')} />Vegano</label>
          <label><input type="checkbox" checked={filtros.sinGluten} onChange={(e) => poner('sinGluten', e.target.checked ? 'true' : '')} />Sin gluten</label>
        </div>
        <div>
          <h3>Precio máximo</h3>
          <select value={filtros.precioMax} onChange={(e) => poner('precioMax', e.target.value)} aria-label="Precio máximo">
            <option value="">Sin límite</option>
            {[5000, 10000, 15000, 20000, 30000].map((v) => <option key={v} value={v}>Hasta ${v.toLocaleString('es-CL')}</option>)}
          </select>
        </div>
      </Filtros>

      <div>
        <Cabecera>
          <div>
            <h1>{filtros.q ? `"${filtros.q}"` : nombreCat || 'Todos los productos'}</h1>
            <div className="activos">
              {filtros.vegano && <Chip tipo="vegano">Vegano</Chip>}
              {filtros.sinGluten && <Chip tipo="aviso">Sin gluten</Chip>}
            </div>
          </div>
          <select value={filtros.orden} onChange={(e) => poner('orden', e.target.value)} aria-label="Ordenar"
            style={{ height: 40, borderRadius: 12, border: '1.5px solid var(--color-borde)', padding: '0 8px', background: 'var(--color-blanco)' }}>
            {ORDENES.map(([v, t]) => <option key={v} value={v}>{t}</option>)}
          </select>
        </Cabecera>

        {res.cargando && !res.datos && <Cargando texto="Buscando..." />}
        {res.error && <Estado texto="No pudimos buscar. Revisa tu conexión." alReintentar={res.recargar} />}
        {res.datos && res.datos.productos.length === 0 && <Estado texto="No encontramos productos con esos filtros. Prueba quitando alguno." />}
        {res.datos && <Grilla>{res.datos.productos.map((p) => <TarjetaProducto key={p.id} p={p} />)}</Grilla>}
        {res.datos?.hayMas && (
          <div style={{ display: 'flex', justifyContent: 'center', marginTop: 'var(--esp-5)' }}>
            <Boton variante="contorno" onClick={() => setPaginas(paginas + 1)} disabled={res.cargando}>Ver más</Boton>
          </div>
        )}
      </div>
    </Marco>
  );
}
