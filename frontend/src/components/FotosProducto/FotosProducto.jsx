import { useId, useRef, useState } from 'react';
import styled from 'styled-components';
import Boton from '../Boton/Boton.jsx';
import Icono from '../Icono/Icono.jsx';
import Imagen from '../Imagen/Imagen.jsx';
import { prepararFoto } from '../../utils/foto.js';

/*
 * Sección "Fotos" del editor de producto: las fotos de más (hasta 4, aparte de la principal).
 * - Miniaturas en orden, con su número. Cada una se puede mover a la izquierda o derecha, hacer principal o borrar.
 * - "Agregar fotos" deja elegir varias a la vez (solo las que caben).
 * Este componente solo muestra y avisa; quien lo usa decide si sube al tiro (al editar) o guarda para después (producto nuevo).
 */
const Caja = styled.div`
  display: grid;
  gap: var(--esp-3);
  .lista { display: grid; grid-template-columns: repeat(auto-fill, minmax(132px, 1fr)); gap: var(--esp-3); }
  .foto { border: 1px solid var(--color-borde); border-radius: var(--radio-l); overflow: hidden; background: var(--color-blanco); display: grid; }
  .vista { aspect-ratio: 1; position: relative; background: var(--color-fondo); }
  .vista img { width: 100%; height: 100%; object-fit: cover; display: block; }
  .numero {
    position: absolute; top: 6px; left: 6px; width: 24px; height: 24px; border-radius: 50%;
    background: var(--color-blanco); display: grid; place-items: center; font-weight: 700; font-size: var(--tam-xs);
    box-shadow: var(--sombra);
  }
  /* (nombre propio: "botones" ya lo usa el formulario del producto y se mezclaban los estilos) */
  .acciones-foto { display: flex; flex-wrap: nowrap; justify-content: space-between; padding: 4px; gap: 2px; }
  .acciones-foto button {
    border: none; background: none; border-radius: 8px; width: 32px; height: 32px; display: grid; place-items: center; cursor: pointer;
  }
  .acciones-foto button:hover:not(:disabled) { background: var(--color-fondo); }
  .acciones-foto button:disabled { opacity: 0.3; cursor: default; }
  .acciones-foto button:focus-visible { outline: 2px solid var(--color-primario); }
  .agregar {
    aspect-ratio: 1; border: 2px dashed var(--color-borde); border-radius: var(--radio-l); background: var(--color-fondo);
    display: grid; place-items: center; align-content: center; gap: 6px; cursor: pointer; color: var(--color-texto-suave);
    font-weight: 600; font-size: var(--tam-s); text-align: center; padding: var(--esp-2);
  }
  .agregar:hover:not(:disabled) { border-color: var(--color-primario); color: var(--color-primario); }
  .agregar:disabled { cursor: default; opacity: 0.6; }
  .nota { color: var(--color-texto-suave); font-size: var(--tam-s); margin: 0; }
  .aviso { margin: 0; font-weight: 600; font-size: var(--tam-s); }
  .aviso.error { color: var(--color-error); }
  input[type='file'] { position: absolute; width: 1px; height: 1px; opacity: 0; pointer-events: none; }
`;

/**
 * - fotos: [{ clave, url }] en orden.
 * - maximo: cuántas caben (4).
 * - ocupado: true mientras sube o guarda (deshabilita los botones).
 * - alAgregar(webp), alBorrar(foto), alMover(posicion, -1 | 1), alPrincipal(foto): lo que pasa con cada botón.
 * - nota: texto de ayuda opcional abajo.
 */
export default function FotosProducto({ fotos, maximo = 4, ocupado, alAgregar, alBorrar, alMover, alPrincipal, nota }) {
  const input = useRef(null);
  const idInput = useId();
  const [aviso, setAviso] = useState(null);
  const caben = maximo - fotos.length;

  // Esta parte prepara y sube (o guarda) las fotos elegidas, una por una, sin pasarse de las que caben
  const elegir = async (e) => {
    const archivos = [...(e.target.files || [])];
    e.target.value = '';                              // así se puede volver a elegir la misma
    if (!archivos.length) return;
    setAviso(null);
    const usar = archivos.slice(0, caben);
    try {
      for (const archivo of usar) {
        const webp = await prepararFoto(archivo);      // la convierte a .webp y le saca los datos de la cámara
        await alAgregar(webp);
      }
      if (archivos.length > usar.length) setAviso({ tipo: 'error', texto: `Solo cabían ${usar.length}: cada producto tiene hasta 5 fotos.` });
    } catch (err) {
      setAviso({ tipo: 'error', texto: err.message });
    }
  };

  // Envuelve cada botón para mostrar el error si algo falla
  const hacer = (accion) => async () => {
    setAviso(null);
    try { await accion(); } catch (err) { setAviso({ tipo: 'error', texto: err.message }); }
  };

  return (
    <Caja>
      <div className="lista">
        {fotos.map((f, i) => (
          <div className="foto" key={f.clave}>
            <div className="vista">
              <Imagen src={f.url} alt={`Foto ${i + 2} del producto`} />
              <span className="numero" aria-hidden="true">{i + 2}</span>
            </div>
            <div className="acciones-foto">
              <button type="button" onClick={hacer(() => alMover(i, -1))} disabled={ocupado || i === 0} aria-label={`Mover la foto ${i + 2} a la izquierda`}>
                <Icono carpeta="svg-flechas" nombre="izquierda" tam={18} />
              </button>
              <button type="button" onClick={hacer(() => alPrincipal(f))} disabled={ocupado} aria-label={`Usar la foto ${i + 2} como principal`} title="Usar como principal">
                <Icono nombre="favorito" tam={18} />
              </button>
              <button type="button" onClick={hacer(() => alBorrar(f))} disabled={ocupado} aria-label={`Borrar la foto ${i + 2}`} title="Borrar">
                <Icono nombre="eliminar" tam={18} />
              </button>
              <button type="button" onClick={hacer(() => alMover(i, 1))} disabled={ocupado || i === fotos.length - 1} aria-label={`Mover la foto ${i + 2} a la derecha`}>
                <Icono carpeta="svg-flechas" nombre="derecha" tam={18} />
              </button>
            </div>
          </div>
        ))}
        {caben > 0 && (
          <button type="button" className="agregar" onClick={() => input.current.click()} disabled={ocupado}>
            <Icono nombre="foto" tam={28} />
            {ocupado ? 'Subiendo...' : `Agregar fotos (${caben === 1 ? 'te queda 1' : `te quedan ${caben}`})`}
          </button>
        )}
      </div>
      <input ref={input} id={idInput} type="file" accept="image/jpeg,image/png,image/webp" multiple onChange={elegir} aria-label="Elegir fotos del producto" />
      <p className="nota">{nota || 'Hasta 4 fotos más, aparte de la principal. El corazón la deja como principal; las flechas cambian el orden.'}</p>
      {aviso && <p role="status" className={`aviso ${aviso.tipo}`}>{aviso.texto}</p>}
      {fotos.length === 0 && caben === 0 && <Boton variante="texto" disabled>No caben más fotos</Boton>}
    </Caja>
  );
}
