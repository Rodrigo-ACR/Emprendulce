import { useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Imagen from '../../components/Imagen/Imagen.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { misProductos, cambiarVisible, eliminarProducto } from '../../services/catalogo.js';
import { pesos } from '../../utils/formato.js';

const Cabecera = styled.div`
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--esp-3);
  flex-wrap: wrap;
  margin-bottom: var(--esp-4);
  h1 { font-size: var(--tam-xl); }
`;
const Tabla = styled.table`
  width: 100%;
  border-collapse: collapse;
  background: var(--color-blanco);
  border-radius: var(--radio-l);
  overflow: hidden;
  font-size: var(--tam-s);
  th { text-align: left; padding: var(--esp-3); background: var(--color-fondo); font-family: var(--fuente-botones); }
  td { padding: var(--esp-2) var(--esp-3); border-top: 1px solid var(--color-borde); vertical-align: middle; }
  .nombre { display: flex; gap: var(--esp-2); align-items: center; font-weight: 600; }
  .acciones { display: flex; gap: var(--esp-1); justify-content: flex-end; }
  .acciones button, .acciones a { border: none; background: none; padding: 6px; border-radius: var(--radio-s); display: grid; }
  .acciones button:hover, .acciones a:hover { background: var(--color-fondo); }
  @media (max-width: 720px) { .ocultar-movil { display: none; } }
`;
// Interruptor de "visible en la tienda"
const Interruptor = styled.button`
  width: 44px; height: 24px; border-radius: 12px; border: none; position: relative;
  background: ${(p) => (p['aria-checked'] ? 'var(--color-exito)' : 'var(--color-borde)')};
  &::after { content: ''; position: absolute; top: 3px; left: ${(p) => (p['aria-checked'] ? '23px' : '3px')}; width: 18px; height: 18px; border-radius: 50%; background: #fff; transition: left 0.15s; }
`;

export default function PanelProductos() {
  const lista = useDatos(() => misProductos(), []);
  const [borrar, setBorrar] = useState(null);   // producto que se va a eliminar (abre la ventana de confirmación)
  const [aviso, setAviso] = useState('');

  // Pausa o muestra un producto y recarga la lista
  const alternar = async (p) => {
    try { await cambiarVisible(p.id, !p.visible); setAviso(p.visible ? `${p.nombre} quedó pausado` : `${p.nombre} vuelve a estar en la tienda`); lista.recargar(); }
    catch (e) { setAviso(e.message); }
  };
  // Elimina después de confirmar
  const confirmarBorrar = async () => {
    try { await eliminarProducto(borrar.id); setAviso(`${borrar.nombre} fue eliminado`); setBorrar(null); lista.recargar(); }
    catch (e) { setAviso(e.message); setBorrar(null); }
  };

  return (
    <>
      <Cabecera>
        <h1>Productos</h1>
        <Boton as={Link} to="/panel/productos/nuevo"><Icono nombre="editar" tam={18} />Nuevo producto</Boton>
      </Cabecera>
      {aviso && <p role="status" style={{ marginTop: 0 }}>{aviso}</p>}
      {lista.cargando && <Cargando texto="Cargando tus productos..." />}
      {lista.error && <Estado texto={lista.error.message} alReintentar={lista.recargar} />}
      {lista.datos?.length === 0 && <Estado texto="Todavía no tienes productos. Crea el primero." />}
      {lista.datos?.length > 0 && (
        <Tabla>
          <thead><tr><th>Producto</th><th className="ocultar-movil">Categoría</th><th>Desde</th><th>En la tienda</th><th /></tr></thead>
          <tbody>
            {lista.datos.map((p) => (
              <tr key={p.id}>
                <td><span className="nombre">{/* Miniatura: la foto si tiene, si no el dibujo de la categoría */}{p.foto ? <span style={{ width: 32, height: 32, borderRadius: 8, overflow: 'hidden', flex: 'none' }}><Imagen src={p.foto} alt="" /></span> : <Icono carpeta="svg-categorias" nombre={p.icono} tam={32} />}{p.nombre}{p.vegano && <Chip tipo="vegano">Vegano</Chip>}</span></td>
                <td className="ocultar-movil">{p.categoria}</td>
                <td>{pesos(p.precioDesde)}</td>
                <td><Interruptor type="button" role="switch" aria-checked={p.visible} aria-label={`Mostrar ${p.nombre} en la tienda`} onClick={() => alternar(p)} /></td>
                <td>
                  <div className="acciones">
                    <Link to={`/panel/productos/${p.id}`} aria-label={`Editar ${p.nombre}`}><Icono nombre="editar" tam={20} /></Link>
                    <button type="button" aria-label={`Eliminar ${p.nombre}`} onClick={() => setBorrar(p)}><Icono nombre="eliminar" tam={20} /></button>
                  </div>
                </td>
              </tr>
            ))}
          </tbody>
        </Tabla>
      )}

      {/* Confirmación antes de eliminar */}
      <Modal abierto={!!borrar} alCerrar={() => setBorrar(null)} titulo="Eliminar producto">
        {borrar && (
          <div style={{ textAlign: 'center', display: 'grid', gap: 12 }}>
            <div style={{ justifySelf: 'center' }}><Icono nombre="eliminar" tam={48} /></div>
            <h2 style={{ fontSize: 22 }}>¿Eliminar {borrar.nombre}?</h2>
            <p style={{ margin: 0, color: 'var(--color-texto-suave)' }}>Se quita de tu tienda y de las búsquedas. Sus reseñas y pedidos antiguos quedan guardados.</p>
            <Boton variante="peligro" ancho onClick={confirmarBorrar}>Sí, eliminar</Boton>
            <Boton variante="contorno" ancho onClick={() => { alternar(borrar); setBorrar(null); }} disabled={!borrar.visible}>Mejor solo pausarlo</Boton>
            <Boton variante="texto" onClick={() => setBorrar(null)}>Cancelar</Boton>
          </div>
        )}
      </Modal>
    </>
  );
}
