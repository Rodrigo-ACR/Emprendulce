import { Link } from 'react-router-dom';
import PaginaEnConstruccion from '../../components/PaginaEnConstruccion/PaginaEnConstruccion.jsx';
import Boton from '../../components/Boton/Boton.jsx';

export default function NoEncontrada() {
  return (
    <>
      <PaginaEnConstruccion titulo="Esta página se nos quemó en el horno" descripcion="No encontramos lo que buscabas." icono="torta" />
      <div style={{ display: 'flex', justifyContent: 'center' }}>
        <Boton as={Link} to="/">Volver al inicio</Boton>
      </div>
    </>
  );
}
