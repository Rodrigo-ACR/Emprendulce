import { useEffect } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { detalleProducto } from '../../services/catalogo.js';
import { enlaceProducto } from '../../utils/enlaces.js';

// Direcciones antiguas /producto/<id> (por ejemplo, enlaces que alguien ya compartió):
// busca el producto y manda a su dirección nueva /p/<pastelería>/<producto>, sin dejar el id en el historial.
export default function ProductoAntiguo() {
  const { id } = useParams();
  const ir = useNavigate();
  const { datos, error } = useDatos(() => detalleProducto(id), [id]);

  // En esta parte, apenas llega el producto, cambia la dirección por la nueva
  useEffect(() => {
    if (datos?.slug) ir(enlaceProducto(datos), { replace: true });
  }, [datos, ir]);

  if (error) return <Estado texto="Ese producto no existe o ya no está disponible." />;
  return <Cargando />;
}
