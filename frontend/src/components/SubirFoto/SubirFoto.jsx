import { useEffect, useId, useRef, useState } from 'react';
import styled from 'styled-components';
import Boton from '../Boton/Boton.jsx';
import Icono from '../Icono/Icono.jsx';
import Imagen from '../Imagen/Imagen.jsx';
import { prepararFoto } from '../../utils/foto.js';

const Caja = styled.div`
  display: flex;
  gap: var(--esp-4);
  align-items: flex-start;
  flex-wrap: wrap;
  .vista {
    width: 160px; height: 160px; border-radius: var(--radio-l); overflow: hidden; flex: none;
    background: var(--color-fondo); border: 2px dashed var(--color-borde); display: grid; place-items: center;
  }
  .vista.con-foto { border-style: solid; }
  .acciones { display: grid; gap: var(--esp-2); justify-items: start; }
  .acciones small { color: var(--color-texto-suave); max-width: 300px; }
  input[type='file'] { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }
`;

/**
 * Elegir, ver y quitar una foto.
 * - actual: dirección de la foto que ya tiene (o vacío).
 * - icono: dibujo que se muestra sin foto ({ carpeta, nombre }).
 * - alElegir(webp): recibe la foto ya convertida a .webp. Puede subirla al tiro o guardarla para después.
 * - alQuitar(): quita la foto (opcional).
 */
export default function SubirFoto({ actual, icono, alElegir, alQuitar, texto = 'Foto' }) {
  const idInput = useId();
  const input = useRef(null);
  const [vista, setVista] = useState(actual || '');   // lo que se ve en el cuadrado
  const [trabajando, setTrabajando] = useState(false);
  const [error, setError] = useState('');

  // Si cambia la foto que viene de afuera (por ejemplo, al cargar el producto), se muestra esa
  useEffect(() => { setVista(actual || ''); }, [actual]);

  // Esta parte libera la vista previa local cuando ya no se usa (para no gastar memoria)
  useEffect(() => () => { if (vista.startsWith('blob:')) URL.revokeObjectURL(vista); }, [vista]);

  // Al elegir un archivo: lo prepara (webp, más chico, sin datos de la cámara), lo muestra y se lo pasa a la página
  const elegir = async (e) => {
    const archivo = e.target.files?.[0];
    e.target.value = '';                  // así se puede volver a elegir la misma foto
    if (!archivo) return;
    setError(''); setTrabajando(true);
    try {
      const webp = await prepararFoto(archivo);
      await alElegir(webp);
      setVista(URL.createObjectURL(webp));
    } catch (err) {
      setError(err.message);
    } finally {
      setTrabajando(false);
    }
  };

  // Quitar la foto
  const quitar = async () => {
    setError(''); setTrabajando(true);
    try { await alQuitar(); setVista(''); }
    catch (err) { setError(err.message); }
    finally { setTrabajando(false); }
  };

  return (
    <Caja>
      <div className={`vista${vista ? ' con-foto' : ''}`}>
        {vista ? <Imagen src={vista} alt={`${texto} elegida`} /> : <Icono carpeta={icono?.carpeta} nombre={icono?.nombre || 'cupcake'} tam={88} />}
      </div>
      <div className="acciones">
        <input id={idInput} ref={input} type="file" accept="image/jpeg,image/png,image/webp,image/heic" onChange={elegir} />
        <Boton type="button" variante="contorno" onClick={() => input.current.click()} disabled={trabajando}>
          {trabajando ? 'Preparando...' : vista ? 'Cambiar foto' : 'Elegir foto'}
        </Boton>
        {vista && alQuitar && <Boton type="button" variante="texto" onClick={quitar} disabled={trabajando}>Quitar foto</Boton>}
        <small>JPG, PNG o WEBP, de al menos 200 x 200 píxeles. La achicamos y le quitamos los datos de la cámara antes de subirla.</small>
        {error && <p role="alert" style={{ margin: 0, color: 'var(--color-error)', fontWeight: 600, fontSize: 14 }}>{error}</p>}
      </div>
    </Caja>
  );
}
