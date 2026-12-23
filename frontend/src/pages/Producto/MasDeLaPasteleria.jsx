import { Link } from 'react-router-dom';
import TarjetaProducto from '../../components/TarjetaProducto/TarjetaProducto.jsx';
import FilaDeslizable from '../../components/FilaDeslizable/FilaDeslizable.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { masDeLaPasteleria } from '../../services/catalogo.js';
import { enlacePasteleria } from '../../utils/enlaces.js';

/**
 * Carrusel con otros productos de la misma pastelería (sin el que se está viendo).
 * Si la pastelería no tiene más productos, la sección no aparece.
 * - p: el producto que se está viendo (se usa su id y su pastelería).
 */
export default function MasDeLaPasteleria({ p, Seccion }) {
  const { datos } = useDatos(() => masDeLaPasteleria(p.id), [p.id]);
  if (!datos?.length) return null;
  return (
    <Seccion aria-labelledby="t-mas-pasteleria">
      <div className="titulo">
        <h2 id="t-mas-pasteleria">Más de {p.pasteleria.nombre}</h2>
        <Link className="ver" to={enlacePasteleria(p.pasteleria.slug)}>Ver pastelería</Link>
      </div>
      <FilaDeslizable etiqueta={`Más productos de ${p.pasteleria.nombre}`} ancho="260px" anchoCelular="72%">
        {datos.map((x) => <TarjetaProducto key={x.id} p={x} />)}
      </FilaDeslizable>
    </Seccion>
  );
}
