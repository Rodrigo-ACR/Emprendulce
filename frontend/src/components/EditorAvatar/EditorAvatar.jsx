import { useMemo, useState } from 'react';
import styled from 'styled-components';
import Modal from '../Modal/Modal.jsx';
import Boton from '../Boton/Boton.jsx';
import Avatar from '../Avatar/Avatar.jsx';
import { PALETA, partesDe, imagenAvatar, imagenResaltada, limpiarColores } from '../../utils/avatarColores.js';

/*
 * Ventana "Edita tu avatar": elegir el dibujo y cambiarle los colores por partes.
 * - Izquierda: la vista previa (al pasar por una parte, se resalta en el dibujo).
 * - Partes de tu avatar: cada color del dibujo con su nombre (Cara, Pelo, Ropa...); se toca una y se pinta.
 * - Paleta: colores rápidos y el "+" para elegir cualquier color.
 * - Abajo, los grupos de avatares que puede usar según su rol.
 */
const Caja = styled.div`
  display: grid;
  gap: var(--esp-4);

  .cabeza { display: flex; justify-content: space-between; align-items: center; gap: var(--esp-3); }
  .cabeza h2 { margin: 0; font-size: var(--tam-l); }
  .rol { font-size: var(--tam-xs); font-weight: 700; padding: 3px 10px; border-radius: 999px; }
  .rol.cliente { background: #FBE3E9; color: #B5476A; }
  .rol.pasteleria { background: #E1F5EE; color: #0F6E56; }
  .rol.admin { background: var(--color-texto); color: var(--dorado-claro); }

  /* Vista previa + colores lado a lado; en celular uno bajo el otro */
  .editor { display: grid; grid-template-columns: 180px 1fr; gap: var(--esp-4); align-items: start; }
  .vista { display: grid; gap: var(--esp-2); justify-items: center; }
  .vista .marco { width: 160px; height: 160px; border-radius: 50%; background: var(--color-portada); overflow: hidden; box-shadow: var(--sombra-sm); }
  .vista img { width: 100%; height: 100%; display: block; }
  .editando { margin: 0; font-size: var(--tam-s); color: var(--color-texto-suave); text-align: center; }
  .editando b { color: var(--color-texto); }

  h3 { margin: 0 0 var(--esp-2); font-size: var(--tam-s); font-family: var(--fuente-botones); }
  .partes { display: grid; grid-template-columns: repeat(auto-fill, minmax(120px, 1fr)); gap: 6px; max-height: 170px; overflow: auto; padding: 2px; }
  .parte { display: flex; align-items: center; gap: 8px; border: 2px solid var(--color-borde); background: var(--color-blanco); border-radius: var(--radio-m); padding: 5px 8px; cursor: pointer; font-size: var(--tam-xs); text-align: left; color: var(--color-texto); }
  .parte i { width: 20px; height: 20px; border-radius: 50%; border: 1px solid rgba(0,0,0,.15); flex: none; }
  .parte[aria-pressed='true'] { border-color: var(--color-primario); background: var(--color-fondo); }
  .parte.cambio span::after { content: ' *'; color: var(--color-primario); font-weight: 700; }
  .parte:focus-visible, .color:focus-visible, .libre:focus-within, .av:focus-visible { outline: 2px solid var(--color-primario); outline-offset: 2px; }

  .paleta { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
  .color { width: 30px; height: 30px; border-radius: 50%; border: 2px solid rgba(0,0,0,.12); cursor: pointer; padding: 0; }
  .color[aria-pressed='true'] { box-shadow: 0 0 0 3px var(--color-blanco), 0 0 0 5px var(--color-primario); }
  /* "+" para cualquier color: el input de color queda encima, invisible, y abre el selector del sistema */
  .libre { position: relative; width: 30px; height: 30px; border-radius: 50%; border: 2px dashed var(--color-borde); display: grid; place-items: center; font-weight: 700; color: var(--color-texto-suave); overflow: hidden; }
  .libre input { position: absolute; inset: 0; opacity: 0; cursor: pointer; width: 100%; height: 100%; }
  .restaurar { background: none; border: none; color: var(--color-primario); font-weight: 600; font-size: var(--tam-s); cursor: pointer; padding: 0; margin-top: var(--esp-2); }
  .restaurar:disabled { color: var(--color-texto-suave); cursor: default; }

  .grupo h3 { display: flex; align-items: center; gap: 8px; }
  .etq { font-size: 11px; padding: 2px 8px; border-radius: 999px; font-weight: 700; }
  .etq.esp { background: #EFE6FB; color: #6B3FB0; }
  .etq.chef { background: #E1F5EE; color: #0F6E56; }
  .etq.adm { background: var(--color-texto); color: var(--dorado-claro); }
  .avatares { display: grid; grid-template-columns: repeat(auto-fill, minmax(52px, 1fr)); gap: 6px; }
  .av { border: 3px solid transparent; border-radius: 50%; padding: 2px; background: none; cursor: pointer; display: grid; place-items: center; }
  .av:hover { border-color: var(--color-borde); }
  .av[aria-checked='true'] { border-color: var(--color-primario); }

  .pie { display: flex; justify-content: flex-end; gap: var(--esp-2); flex-wrap: wrap; align-items: center; }
  .error { color: var(--color-error); font-weight: 600; font-size: var(--tam-s); margin: 0; margin-right: auto; }

  @media (max-width: 600px) {
    .editor { grid-template-columns: 1fr; }
    .vista .marco { width: 130px; height: 130px; }
  }
`;

// Grupos de avatares y quién los ve (igual que lo que acepta el servidor)
const NORMALES = Array.from({ length: 20 }, (_, i) => `usuario-${String(i + 1).padStart(2, '0')}`);
const GRUPOS = [
  { id: 'normales', titulo: 'Normales', lista: NORMALES, roles: ['cliente', 'pasteleria', 'admin'] },
  { id: 'especiales', titulo: 'Especiales', etiqueta: ['esp', 'Especial'], lista: ['alien', 'robot', 'heisenberg'], roles: ['cliente', 'pasteleria', 'admin'] },
  { id: 'chef', titulo: 'De chef', etiqueta: ['chef', 'Chef'], lista: ['chef-mujer', 'chef-hombre'], roles: ['pasteleria', 'admin'] },
  { id: 'admin', titulo: 'Administración', etiqueta: ['adm', 'Admin'], lista: ['admin'], roles: ['admin'] },
];
const ROLES = { cliente: 'Clienta', pasteleria: 'Pastelería', admin: 'Administrador' };

/**
 * - abierto / alCerrar: si se ve la ventana.
 * - rol: cliente, pasteleria o admin (decide qué avatares salen).
 * - avatar, colores: lo que tiene guardado ahora.
 * - alGuardar(avatar, colores): guarda en el servidor (devuelve una promesa; si falla, se muestra el error).
 */
export default function EditorAvatar({ abierto, alCerrar, rol = 'cliente', avatar, colores, alGuardar }) {
  // Estado de la ventana: el dibujo, los colores cambiados y la parte que se está pintando
  const [elegido, setElegido] = useState(avatar || 'usuario-11');
  const [mapa, setMapa] = useState(() => limpiarColores(colores));
  const [sel, setSel] = useState(null);
  const [encima, setEncima] = useState(null);     // parte bajo el mouse (se resalta en la vista)
  const [guardando, setGuardando] = useState(false);
  const [error, setError] = useState(null);

  // 1. Las partes del dibujo elegido (se calculan una vez por dibujo)
  const partes = useMemo(() => (abierto ? partesDe(elegido) : []), [abierto, elegido]);
  const actual = partes.find((p) => p.color === sel) || partes[0];

  // 2. Cambiar de dibujo: los colores de antes no le sirven al nuevo, se parte con los suyos
  const elegirDibujo = (a) => {
    if (a === elegido) return;
    setElegido(a);
    setMapa({});
    setSel(null);
  };

  // 3. Pintar la parte elegida (si se elige su color original, se quita el cambio)
  const pintar = (nuevo) => {
    if (!actual) return;
    const c = nuevo.toUpperCase();
    setMapa((m) => {
      const copia = { ...m };
      if (c === actual.color) delete copia[actual.color]; else copia[actual.color] = c;
      return copia;
    });
  };

  // 4. Guardar: se manda al servidor y se cierra; si falla, queda abierta con el aviso
  const guardar = async () => {
    setGuardando(true); setError(null);
    try {
      await alGuardar(elegido, mapa);
      alCerrar();
    } catch (err) {
      setError(err.message || 'No se pudo guardar el avatar.');
    } finally {
      setGuardando(false);
    }
  };

  const vista = encima ? imagenResaltada(elegido, mapa, encima) : imagenAvatar(elegido, mapa);
  const colorActual = actual ? (mapa[actual.color] || actual.color) : '#E8708A';

  return (
    <Modal abierto={abierto} alCerrar={alCerrar} titulo="Edita tu avatar" ancho={720}>
      <Caja>
        <div className="cabeza">
          <h2>Edita tu avatar</h2>
          <span className={`rol ${rol}`}>{ROLES[rol] || 'Clienta'}</span>
        </div>

        <div className="editor">
          {/* Vista previa */}
          <div className="vista">
            <div className="marco"><img src={vista} alt="Vista previa de tu avatar" /></div>
            {actual && <p className="editando" aria-live="polite">Editando: <b>{actual.nombre}</b></p>}
          </div>

          {/* Partes y paleta */}
          <div>
            <h3 id="t-partes">Partes de tu avatar</h3>
            <div className="partes" role="group" aria-labelledby="t-partes">
              {partes.map((p) => (
                <button key={p.color} type="button" className={`parte${mapa[p.color] ? ' cambio' : ''}`}
                        aria-pressed={actual?.color === p.color} aria-label={`Editar ${p.nombre}`}
                        onClick={() => setSel(p.color)}
                        onMouseEnter={() => setEncima(p.color)} onMouseLeave={() => setEncima(null)}
                        onFocus={() => setEncima(p.color)} onBlur={() => setEncima(null)}>
                  <i style={{ background: mapa[p.color] || p.color }} />
                  <span>{p.nombre}</span>
                </button>
              ))}
            </div>

            <h3 id="t-paleta" style={{ marginTop: 'var(--esp-3)' }}>Color</h3>
            <div className="paleta" role="group" aria-labelledby="t-paleta">
              {PALETA.map((c) => (
                <button key={c} type="button" className="color" style={{ background: c }}
                        aria-pressed={colorActual === c} aria-label={`Usar ${c}`} onClick={() => pintar(c)} />
              ))}
              <label className="libre" title="Cualquier color">
                <input type="color" value={colorActual.toLowerCase()} aria-label="Elegir cualquier color"
                       onChange={(e) => pintar(e.target.value)} />
                <span aria-hidden="true">+</span>
              </label>
            </div>
            <button type="button" className="restaurar" disabled={Object.keys(mapa).length === 0} onClick={() => setMapa({})}>
              Restaurar colores
            </button>
          </div>
        </div>

        {/* Dibujos que puede usar según su rol */}
        {GRUPOS.filter((g) => g.roles.includes(rol)).map((g) => (
          <div className="grupo" key={g.id}>
            <h3 id={`g-${g.id}`}>{g.titulo}{g.etiqueta && <span className={`etq ${g.etiqueta[0]}`}>{g.etiqueta[1]}</span>}</h3>
            <div className="avatares" role="radiogroup" aria-labelledby={`g-${g.id}`}>
              {g.lista.map((a) => (
                <button key={a} type="button" className="av" role="radio" aria-checked={elegido === a}
                        aria-label={`Avatar ${a.replace('-', ' ')}`} onClick={() => elegirDibujo(a)}>
                  <Avatar nombre={a} colores={elegido === a ? mapa : null} tam={44} />
                </button>
              ))}
            </div>
          </div>
        ))}

        <div className="pie">
          {error && <p className="error" role="alert">{error}</p>}
          <Boton variante="contorno" onClick={alCerrar}>Cancelar</Boton>
          <Boton onClick={guardar} disabled={guardando}>{guardando ? 'Guardando...' : 'Guardar avatar'}</Boton>
        </div>
      </Caja>
    </Modal>
  );
}
