import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import Verificado from '../../components/Verificado/Verificado.jsx';
import { pasteleriasAdmin, cambiarPasteleria } from '../../services/reportes.js';
import { pesos } from '../../utils/formato.js';

const Marco = styled.div`
  display: grid;
  gap: var(--esp-4);
  h1 { font-size: 30px; }
  .sub { color: var(--color-texto-suave); margin: 0; }
  .filtros { display: flex; gap: var(--esp-3); flex-wrap: wrap; }
  .filtros input, .filtros select { height: 44px; border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: 0 var(--esp-3); background: var(--color-blanco); font: inherit; }
  .filtros input { flex: 1; min-width: 200px; }
  .tabla { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); overflow-x: auto; }
  table { width: 100%; border-collapse: collapse; font-size: var(--tam-s); min-width: 760px; }
  th { text-align: left; color: var(--color-texto-suave); font-weight: 600; padding: var(--esp-3); border-bottom: 1px solid var(--color-borde); }
  td { padding: var(--esp-3); border-bottom: 1px solid var(--color-borde); vertical-align: middle; }
  tr.suspendida td { opacity: 0.6; }
  .nombre { display: flex; gap: 6px; align-items: center; font-weight: 600; }
  .acciones { display: flex; gap: var(--esp-2); justify-content: flex-end; }
`;

export default function AdminPastelerias() {
  const [q, setQ] = useState('');
  const [estado, setEstado] = useState('');
  const [lista, setLista] = useState(null);
  const [error, setError] = useState('');
  const [confirmar, setConfirmar] = useState(null);   // pastelería a suspender o reactivar
  const [aviso, setAviso] = useState('');

  // Esta parte busca las pastelerías; espera 300 ms después de escribir para no consultar en cada letra
  useEffect(() => {
    const t = setTimeout(() => {
      pasteleriasAdmin(q, estado).then(setLista).catch((e) => setError(e.message));
    }, 300);
    return () => clearTimeout(t);
  }, [q, estado]);

  // Aplica un cambio y actualiza esa fila en la tabla
  const cambiar = async (p, datos, texto) => {
    try {
      const r = await cambiarPasteleria(p.id, datos);
      setLista((l) => l.map((x) => (x.id === p.id ? { ...x, ...r } : x)));
      setAviso(texto);
    } catch (e) { setAviso(e.message); }
  };

  if (error) return <Estado texto={error} />;
  const activas = lista?.filter((p) => p.estado === 'activa').length ?? 0;

  return (
    <Marco>
      <div>
        <h1>Pastelerías</h1>
        <p className="sub">{lista ? `${activas} activas en la plataforma.` : ''}</p>
      </div>
      <div className="filtros">
        <input type="search" value={q} onChange={(e) => setQ(e.target.value)} placeholder="Buscar por nombre o comuna" aria-label="Buscar pastelería" />
        <select value={estado} onChange={(e) => setEstado(e.target.value)} aria-label="Filtrar por estado">
          <option value="">Todos los estados</option>
          <option value="activa">Activas</option>
          <option value="suspendida">Suspendidas</option>
          <option value="pausada">Pausadas</option>
          <option value="vacaciones">De vacaciones</option>
        </select>
      </div>
      {aviso && <p role="status" style={{ margin: 0 }}>{aviso}</p>}
      {!lista ? <Cargando /> : lista.length === 0 ? <Estado texto="No hay pastelerías con esa búsqueda." /> : (
        <div className="tabla">
          <table>
            <thead><tr><th>Pastelería</th><th>Comuna</th><th>Estrellas</th><th>Productos</th><th>Ventas del mes</th><th>Estado</th><th /></tr></thead>
            <tbody>
              {lista.map((p) => (
                <tr key={p.id} className={p.estado === 'suspendida' ? 'suspendida' : ''}>
                  <td><span className="nombre"><Link to={`/p/${p.slug}`}>{p.nombre}</Link>{p.verificada && <Verificado />}</span><small style={{ color: 'var(--color-texto-suave)' }}>{p.duena}</small></td>
                  <td>{p.comuna}</td>
                  <td>{p.total_resenas ? `${Number(p.promedio).toFixed(1).replace('.', ',')} (${p.total_resenas})` : 'Sin reseñas'}</td>
                  <td>{p.productos}</td>
                  <td>{pesos(p.ventas_mes)} <small style={{ color: 'var(--color-texto-suave)' }}>({p.pedidos_mes})</small></td>
                  <td><Chip tipo={p.estado === 'activa' ? 'vegano' : 'aviso'}>{p.estado}</Chip></td>
                  <td>
                    <div className="acciones">
                      <Boton variante="texto" onClick={() => cambiar(p, { verificada: !p.verificada }, p.verificada ? `Le quitaste el sello a ${p.nombre}.` : `${p.nombre} ahora está verificada.`)}>
                        {p.verificada ? 'Quitar sello' : 'Verificar'}
                      </Boton>
                      {(p.estado === 'activa' || p.estado === 'suspendida') && (
                        <Boton variante={p.estado === 'activa' ? 'peligro' : 'contorno'} onClick={() => setConfirmar(p)}>{p.estado === 'activa' ? 'Suspender' : 'Reactivar'}</Boton>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <Modal abierto={!!confirmar} alCerrar={() => setConfirmar(null)} titulo="Confirmar">
        {confirmar && (
          <div style={{ display: 'grid', gap: 12, textAlign: 'center' }}>
            <h2 style={{ fontSize: 22 }}>{confirmar.estado === 'activa' ? `¿Suspender ${confirmar.nombre}?` : `¿Reactivar ${confirmar.nombre}?`}</h2>
            <p style={{ margin: 0, color: 'var(--color-texto-suave)' }}>
              {confirmar.estado === 'activa'
                ? 'Deja de aparecer en el catálogo y en Miga, y no recibe pedidos nuevos. Los pedidos que ya tiene siguen su curso.'
                : 'Vuelve a aparecer en el catálogo y a recibir pedidos.'}
            </p>
            <Boton ancho variante={confirmar.estado === 'activa' ? 'peligro' : 'primario'} onClick={() => {
              const nuevo = confirmar.estado === 'activa' ? 'suspendida' : 'activa';
              cambiar(confirmar, { estado: nuevo }, nuevo === 'suspendida' ? `${confirmar.nombre} quedó suspendida.` : `${confirmar.nombre} está activa de nuevo.`);
              setConfirmar(null);
            }}>{confirmar.estado === 'activa' ? 'Sí, suspender' : 'Sí, reactivar'}</Boton>
            <Boton variante="texto" onClick={() => setConfirmar(null)}>Cancelar</Boton>
          </div>
        )}
      </Modal>
    </Marco>
  );
}
