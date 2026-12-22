import { useEffect, useRef, useState } from 'react';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import BannerPortada from '../../components/BannerPortada/BannerPortada.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import { verPortada, subirPortada, quitarPortada } from '../../services/archivos.js';
import { prepararFoto } from '../../utils/foto.js';

const Marco = styled.div`
  display: grid;
  gap: var(--esp-4);
  h1 { font-size: 30px; }
  .sub { color: var(--color-texto-suave); margin: 0; max-width: 640px; }
  .acciones { display: flex; gap: var(--esp-3); flex-wrap: wrap; align-items: center; }
  .reglas { color: var(--color-texto-suave); font-size: var(--tam-s); margin: 0; }
  .aviso { margin: 0; font-weight: 600; }
  .aviso.error { color: var(--color-error); }
  .aviso.ok { color: var(--color-exito); }
  input[type='file'] { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }
`;

// Reglas del banner: las mismas que revisa el servidor (Archivos), aquí solo para avisar antes de subir
const REGLAS = { ladoMaximo: 2000, horizontal: true, minimo: { ancho: 1000, alto: 400, mensaje: 'La imagen debe medir al menos 1000 x 400 píxeles.' } };

/**
 * El admin elige la imagen del banner de la portada.
 * 1. Muestra cómo se ve el banner ahora (con la diagonal difuminada).
 * 2. Al elegir una imagen: la prepara (webp, sin datos de la cámara), la sube y la vista se actualiza.
 * 3. "Quitar imagen" vuelve al dibujo de la torta (pide confirmar).
 */
export default function AdminPortada() {
  const input = useRef(null);
  const [foto, setFoto] = useState(undefined);   // undefined = cargando; null = sin imagen
  const [trabajando, setTrabajando] = useState(false);
  const [aviso, setAviso] = useState(null);      // { tipo: 'ok' | 'error', texto }
  const [confirmar, setConfirmar] = useState(false);

  // 1. Esta parte carga cuál es la imagen actual
  useEffect(() => {
    verPortada().then((r) => setFoto(r?.foto || null)).catch(() => setFoto(null));
  }, []);

  // 2. Elegir y subir una imagen nueva
  const elegir = async (e) => {
    const archivo = e.target.files?.[0];
    e.target.value = '';                         // así se puede volver a elegir la misma
    if (!archivo) return;
    setAviso(null); setTrabajando(true);
    try {
      const webp = await prepararFoto(archivo, REGLAS);
      const r = await subirPortada(webp);
      setFoto(r.foto);
      setAviso({ tipo: 'ok', texto: 'Listo, el banner ya tiene la imagen nueva. En la portada se ve en menos de un minuto.' });
    } catch (err) {
      setAviso({ tipo: 'error', texto: err.message });
    } finally {
      setTrabajando(false);
    }
  };

  // 3. Quitar la imagen (después de confirmar)
  const quitar = async () => {
    setConfirmar(false); setAviso(null); setTrabajando(true);
    try {
      await quitarPortada();
      setFoto(null);
      setAviso({ tipo: 'ok', texto: 'Quitaste la imagen. La portada vuelve a mostrar el dibujo de la torta.' });
    } catch (err) {
      setAviso({ tipo: 'error', texto: err.message });
    } finally {
      setTrabajando(false);
    }
  };

  if (foto === undefined) return <Cargando />;

  return (
    <Marco>
      <div>
        <h1>Banner de la portada</h1>
        <p className="sub">Es lo primero que se ve al entrar a Emprendulce. La imagen va a la derecha, cortada en diagonal y difuminada hacia el texto.</p>
      </div>

      {/* Vista previa: el mismo banner que ve la gente en la portada */}
      <BannerPortada foto={foto}>
        <h1>Lo más rico de tu barrio, <em>hecho a mano</em></h1>
        <p>Tortas, kuchenes y galletas de pastelerías chicas y emprendedores de tu comuna. Lo que sobra hoy, a mitad de precio.</p>
      </BannerPortada>

      <div className="acciones">
        <input ref={input} type="file" accept="image/jpeg,image/png,image/webp" onChange={elegir} aria-label="Elegir imagen del banner" />
        <Boton onClick={() => input.current.click()} disabled={trabajando}>
          {trabajando ? 'Subiendo...' : foto ? 'Cambiar imagen' : 'Elegir imagen'}
        </Boton>
        {foto && <Boton variante="contorno" onClick={() => setConfirmar(true)} disabled={trabajando}>Quitar imagen</Boton>}
      </div>
      <p className="reglas">JPG, PNG o WEBP horizontal, de al menos 1000 x 400 píxeles (ideal 1600 x 600). Lo importante de la foto conviene que quede a la derecha: la parte izquierda se difumina bajo el texto.</p>
      {aviso && <p role="status" className={`aviso ${aviso.tipo}`}>{aviso.texto}</p>}

      <Modal abierto={confirmar} titulo="¿Quitar la imagen del banner?" alCerrar={() => setConfirmar(false)}>
        <p>La portada vuelve a mostrar el dibujo de la torta. Puedes poner otra imagen cuando quieras.</p>
        <div style={{ display: 'flex', gap: 'var(--esp-3)', flexWrap: 'wrap' }}>
          <Boton onClick={quitar}>Sí, quitar</Boton>
          <Boton variante="contorno" onClick={() => setConfirmar(false)}>Cancelar</Boton>
        </div>
      </Modal>
    </Marco>
  );
}
