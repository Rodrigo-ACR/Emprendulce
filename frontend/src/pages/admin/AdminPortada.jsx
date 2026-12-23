import { useEffect, useRef, useState } from 'react';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import BannerPortada from '../../components/BannerPortada/BannerPortada.jsx';
import Modal from '../../components/Modal/Modal.jsx';
import AdminBanners from './AdminBanners.jsx';
import { verPortada, subirPortada, quitarPortada, ajustarPortada } from '../../services/archivos.js';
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

  /* Esta parte arma el cuadro de ajuste: tres barras (a los lados, arriba/abajo, zoom) y sus botones */
  .ajuste {
    display: grid;
    gap: var(--esp-3);
    padding: var(--esp-4);
    background: var(--color-blanco);
    border: 1px solid var(--color-borde);
    border-radius: var(--radio-l);
    max-width: 640px;
  }
  .ajuste h2 { font-size: var(--tam-l); margin: 0; }
  .barra { display: grid; grid-template-columns: 150px 1fr 52px; gap: var(--esp-3); align-items: center; }
  .barra label { font-weight: 600; }
  .barra output { text-align: right; color: var(--color-texto-suave); font-variant-numeric: tabular-nums; }
  input[type='range'] { width: 100%; accent-color: var(--color-primario); }
  .pendiente { color: var(--color-texto-suave); font-size: var(--tam-s); margin: 0; }
  @media (max-width: 560px) {
    .barra { grid-template-columns: 1fr 52px; }
    .barra label { grid-column: 1 / -1; }
  }
`;

const CENTRADO = { x: 50, y: 50, zoom: 100 };

// Las tres barras del ajuste: qué valor cambian, su nombre y sus límites (los mismos que revisa el servidor)
const BARRAS = [
  { clave: 'x', nombre: 'A los lados', min: 0, max: 100, texto: (v) => `${v}%` },
  { clave: 'y', nombre: 'Arriba y abajo', min: 0, max: 100, texto: (v) => `${v}%` },
  { clave: 'zoom', nombre: 'Acercar', min: 100, max: 200, texto: (v) => `${(v / 100).toFixed(1)}x` },
];

// Reglas del banner: las mismas que revisa el servidor (Archivos), aquí solo para avisar antes de subir
const REGLAS = { ladoMaximo: 2000, horizontal: true, minimo: { ancho: 1000, alto: 400, mensaje: 'La imagen debe medir al menos 1000 x 400 píxeles.' } };

/**
 * El admin elige la imagen del banner de la portada.
 * 1. Muestra cómo se ve el banner ahora (con la diagonal difuminada).
 * 2. Al elegir una imagen: la prepara (webp, sin datos de la cámara), la sube y la vista se actualiza.
 * 3. Ajuste: con las barras (o arrastrando la imagen en la vista previa) se elige qué parte se ve y cuánto
 *    se acerca. La vista previa cambia al tiro; en la portada cambia recién al apretar "Guardar ajuste".
 * 4. "Quitar imagen" vuelve al dibujo de la torta (pide confirmar).
 */
export default function AdminPortada() {
  const input = useRef(null);
  const [foto, setFoto] = useState(undefined);   // undefined = cargando; null = sin imagen
  const [trabajando, setTrabajando] = useState(false);
  const [aviso, setAviso] = useState(null);      // { tipo: 'ok' | 'error', texto }
  const [confirmar, setConfirmar] = useState(false);
  const [ajuste, setAjuste] = useState(CENTRADO);         // lo que se ve en la vista previa
  const [guardado, setGuardado] = useState(CENTRADO);     // lo que está guardado en el servidor

  // 1. Esta parte carga cuál es la imagen actual y cómo está acomodada
  useEffect(() => {
    verPortada()
      .then((r) => {
        setFoto(r?.foto || null);
        const a = r?.ajuste || CENTRADO;
        setAjuste(a); setGuardado(a);
      })
      .catch(() => setFoto(null));
  }, []);

  // true si la vista previa tiene cambios que todavía no se guardan
  const hayCambios = ajuste.x !== guardado.x || ajuste.y !== guardado.y || ajuste.zoom !== guardado.zoom;

  // 3. Guardar el ajuste en el servidor
  const guardarAjuste = async () => {
    setAviso(null); setTrabajando(true);
    try {
      const a = await ajustarPortada(ajuste);
      setGuardado(a); setAjuste(a);
      setAviso({ tipo: 'ok', texto: 'Ajuste guardado. En la portada se ve en menos de un minuto.' });
    } catch (err) {
      setAviso({ tipo: 'error', texto: err.message });
    } finally {
      setTrabajando(false);
    }
  };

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
      setAjuste(CENTRADO); setGuardado(CENTRADO);   // imagen nueva = parte centrada
      setAviso({ tipo: 'ok', texto: 'Listo, el banner ya tiene la imagen nueva. En la portada se ve en menos de un minuto.' });
    } catch (err) {
      setAviso({ tipo: 'error', texto: err.message });
    } finally {
      setTrabajando(false);
    }
  };

  // 4. Quitar la imagen (después de confirmar)
  const quitar = async () => {
    setConfirmar(false); setAviso(null); setTrabajando(true);
    try {
      await quitarPortada();
      setFoto(null);
      setAjuste(CENTRADO); setGuardado(CENTRADO);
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
        <h1>Banners de la portada</h1>
        <p className="sub">Es lo primero que se ve al entrar a Emprendulce: un carrusel con los banners activos.</p>
      </div>

      {/* Lista de banners: activar, ordenar, crear y editar los propios */}
      <AdminBanners />

      <div>
        <h2 style={{ fontSize: 'var(--tam-l)', margin: 0 }}>Banner principal</h2>
        <p className="sub">"Lo más rico de tu barrio". La imagen va a la derecha, cortada en diagonal y difuminada hacia el texto.</p>
      </div>

      {/* Vista previa: el mismo banner que ve la gente en la portada */}
      <BannerPortada foto={foto} ajuste={ajuste} alMover={(xy) => setAjuste((a) => ({ ...a, ...xy }))}>
        <h1>Lo más rico de tu barrio, <em>hecho a mano</em></h1>
        <p>Tortas, kuchenes y galletas de pastelerías chicas y emprendedores de tu comuna. Lo que sobra hoy, a mitad de precio.</p>
      </BannerPortada>

      <div className="acciones">
        <input ref={input} type="file" accept="image/jpeg,image/png,image/webp" onChange={elegir} aria-label="Elegir imagen del banner principal" />
        <Boton onClick={() => input.current.click()} disabled={trabajando}>
          {trabajando ? 'Subiendo...' : foto ? 'Cambiar imagen' : 'Elegir imagen'}
        </Boton>
        {foto && <Boton variante="contorno" onClick={() => setConfirmar(true)} disabled={trabajando}>Quitar imagen</Boton>}
      </div>
      <p className="reglas">JPG, PNG o WEBP horizontal, de al menos 1000 x 400 píxeles (ideal 1600 x 600). La imagen ocupa la mitad derecha del banner; después de subirla la puedes acomodar.</p>
      {aviso && <p role="status" className={`aviso ${aviso.tipo}`}>{aviso.texto}</p>}

      {/* Ajuste de la imagen: solo cuando hay una puesta */}
      {foto && (
        <section className="ajuste" aria-labelledby="titulo-ajuste">
          <h2 id="titulo-ajuste">Acomodar la imagen</h2>
          <p className="pendiente">Mueve las barras o arrastra la imagen en la vista previa.</p>
          {BARRAS.map((b) => (
            <div className="barra" key={b.clave}>
              <label htmlFor={`ajuste-${b.clave}`}>{b.nombre}</label>
              <input id={`ajuste-${b.clave}`} type="range" min={b.min} max={b.max} step="1" value={ajuste[b.clave]}
                     onChange={(e) => setAjuste((a) => ({ ...a, [b.clave]: Number(e.target.value) }))} />
              <output htmlFor={`ajuste-${b.clave}`}>{b.texto(ajuste[b.clave])}</output>
            </div>
          ))}
          <div className="acciones">
            <Boton onClick={guardarAjuste} disabled={trabajando || !hayCambios}>Guardar ajuste</Boton>
            <Boton variante="contorno" onClick={() => setAjuste(CENTRADO)} disabled={trabajando}>Centrar</Boton>
            {hayCambios && <Boton variante="contorno" onClick={() => setAjuste(guardado)} disabled={trabajando}>Deshacer</Boton>}
          </div>
          {hayCambios && <p className="pendiente">Tienes cambios sin guardar: la portada sigue como antes hasta que guardes.</p>}
        </section>
      )}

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
