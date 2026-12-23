import { useEffect, useState } from 'react';
import { useNavigate, useParams, useLocation, Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import SubirFoto from '../../components/SubirFoto/SubirFoto.jsx';
import FotosProducto from '../../components/FotosProducto/FotosProducto.jsx';
import { categorias, alergenos, leerMiProducto, crearProducto, editarProducto } from '../../services/catalogo.js';
import { subirFotoProducto, quitarFotoProducto, galeriaProducto, agregarFotoProducto, borrarFotoGaleria,
  ordenarFotosGaleria, fotoGaleriaAPrincipal } from '../../services/archivos.js';

const Formulario = styled.form`
  display: grid;
  gap: var(--esp-4);
  max-width: 760px;
  h1 { font-size: var(--tam-xl); }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-3); }
  .caja h2 { font-family: var(--fuente-botones); font-size: var(--tam-l); }
  label { display: grid; gap: 4px; font-size: var(--tam-s); font-weight: 600; }
  input, select, textarea { border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: var(--esp-2) var(--esp-3); background: var(--color-fondo); font-weight: 400; }
  input, select { height: 44px; }
  input:focus, select:focus, textarea:focus { outline: none; border-color: var(--color-primario); box-shadow: var(--foco); }
  .fila { display: grid; grid-template-columns: 2fr 1fr 1fr 44px; gap: var(--esp-2); align-items: end; }
  .marcas { display: flex; gap: var(--esp-4); flex-wrap: wrap; }
  .marcas label { display: flex; flex-direction: row; align-items: center; gap: var(--esp-2); font-weight: 400; }
  .marcas input { height: auto; accent-color: var(--color-primario); }
  .quitar { border: none; background: none; padding: 10px; }
  .quitar img { max-width: none; }   /* sin esto, el ícono se achica a 0 dentro de la columna */
  .botones { display: flex; gap: var(--esp-3); justify-content: flex-end; flex-wrap: wrap; }
  .contador { font-weight: 400; color: var(--color-texto-suave); font-size: var(--tam-xs); justify-self: end; }
  @media (max-width: 600px) { .fila { grid-template-columns: 1fr 1fr; } }
`;

// Un tamaño vacío para agregar
const TAMANO_VACIO = { id: null, nombre: '', porciones: '', precio: '' };

export default function ProductoFormulario() {
  const { id } = useParams();            // sin id = producto nuevo
  const editando = Boolean(id);
  const ir = useNavigate();
  const lugar = useLocation();
  const [cats, setCats] = useState([]);
  const [alers, setAlers] = useState([]);
  const [f, setF] = useState({ nombre: '', descripcion: '', categoriaId: '', esVegano: false, sinGluten: false,
    personalizable: false, diasAnticipo: 0, tamanos: [{ ...TAMANO_VACIO }], alergenos: [] });
  const [cargando, setCargando] = useState(true);
  const [guardando, setGuardando] = useState(false);
  // Si se llegó desde "Nuevo producto" y la foto falló, trae ese aviso
  const [error, setError] = useState(lugar.state?.error || '');
  const [fotoNueva, setFotoNueva] = useState(null);   // en un producto nuevo, la foto espera hasta que se guarde
  const [avisoFoto, setAvisoFoto] = useState('');
  // Fotos de más (hasta 4). Al editar vienen del servidor: [{ clave: id, url }].
  // En un producto nuevo esperan aquí hasta guardarlo: [{ clave, url (vista previa local), webp }].
  const [fotos, setFotos] = useState([]);
  const [vistaNueva, setVistaNueva] = useState('');      // vista previa de la principal en un producto nuevo
  const [subiendo, setSubiendo] = useState(false);

  // Al abrir: trae categorías y alérgenos; si es edición, también el producto
  useEffect(() => {
    Promise.all([categorias(), alergenos(), editando ? leerMiProducto(id) : null, editando ? galeriaProducto(id) : null])
      .then(([c, a, p, g]) => {
        setCats(c); setAlers(a);
        if (p) setF({ ...p, descripcion: p.descripcion || '', tamanos: p.tamanos.map((t) => ({ ...t, porciones: t.porciones ?? '' })) });
        if (g) setFotos(g.fotos.map((x) => ({ clave: x.id, url: x.foto })));
      })
      .catch((e) => setError(e.message))
      .finally(() => setCargando(false));
  }, [id, editando]);

  // Cambia un campo del producto (y borra el aviso de error anterior)
  const poner = (k, v) => { setF({ ...f, [k]: v }); setError(''); };
  // Cambia un campo de un tamaño (posición i)
  const ponerTamano = (i, k, v) => { setF({ ...f, tamanos: f.tamanos.map((t, j) => (j === i ? { ...t, [k]: v } : t)) }); setError(''); };
  // Marca o desmarca un alérgeno
  const alternarAlergeno = (aid) => poner('alergenos', f.alergenos.includes(aid) ? f.alergenos.filter((x) => x !== aid) : [...f.alergenos, aid]);

  // Revisión antes de enviar (el servidor vuelve a revisar todo)
  const problema = !f.nombre.trim() ? 'Falta el nombre'
    : /[<>]/.test(f.nombre) ? 'El nombre no puede tener < ni >'
    : !f.categoriaId ? 'Elige una categoría'
    : f.tamanos.some((t) => !t.nombre.trim() || !t.precio) ? 'Cada tamaño necesita nombre y precio'
    : f.tamanos.some((t) => Number(t.precio) < 500) ? 'El precio mínimo es $500' : '';

  // Envía el formulario: arma los datos con números de verdad y crea o edita
  const guardar = async (e) => {
    e.preventDefault();
    if (problema) { setError(problema); return; }
    setGuardando(true); setError('');
    const datos = {
      nombre: f.nombre.trim(), descripcion: f.descripcion.trim() || null, categoriaId: Number(f.categoriaId),
      esVegano: f.esVegano, sinGluten: f.sinGluten, personalizable: f.personalizable, diasAnticipo: Number(f.diasAnticipo) || 0,
      tamanos: f.tamanos.map((t) => ({ id: t.id || null, nombre: t.nombre.trim(), porciones: t.porciones === '' ? null : Number(t.porciones), precio: Number(t.precio) })),
      alergenos: f.alergenos,
    };
    try {
      if (editando) {
        await editarProducto(id, datos);
      } else {
        const creado = await crearProducto(datos);
        // Esta parte sube la foto elegida, ahora que el producto ya existe y tiene id
        if (fotoNueva || fotos.length) {
          try {
            if (fotoNueva) await subirFotoProducto(creado.id, fotoNueva);
            // Y después las fotos de más, en su orden
            for (const x of fotos) await agregarFotoProducto(creado.id, x.webp);
          } catch (err) {
            // El producto quedó guardado: se abre en edición para que intente subir la foto de nuevo
            ir(`/panel/productos/${creado.id}`, { replace: true, state: { error: `El producto se guardó, pero la foto no se pudo subir: ${err.message}` } });
            return;
          }
        }
      }
      ir('/panel/productos');
    } catch (err) {
      setError(err.message);
    } finally {
      setGuardando(false);
    }
  };

  // Foto: al editar se sube al tiro; en un producto nuevo se guarda para subirla al crear
  const elegirFoto = async (webp) => {
    setAvisoFoto('');
    if (!editando) { setFotoNueva(webp); setVistaNueva(URL.createObjectURL(webp)); return; }
    const r = await subirFotoProducto(id, webp);
    setF((antes) => ({ ...antes, foto: r.foto }));
    setAvisoFoto('Foto guardada.');
  };
  const quitarFoto = async () => {
    setAvisoFoto('');
    if (!editando) { setFotoNueva(null); setVistaNueva(''); return; }
    await quitarFotoProducto(id);
    // Si tenía fotos de más, el servidor deja la primera como principal: se vuelve a pedir la galería
    const g = await galeriaProducto(id);
    aplicarGaleria(g);
    setAvisoFoto(g.principal ? 'Foto quitada. La primera de tus fotos pasó a ser la principal.' : 'Foto quitada. Se mostrará el dibujo de la categoría.');
  };

  // ----- Fotos de más -----
  // Al editar: cada acción va al servidor, que devuelve la galería al día (principal y fotos)
  const aplicarGaleria = (g) => {
    setF((antes) => ({ ...antes, foto: g.principal || null }));
    setFotos(g.fotos.map((x) => ({ clave: x.id, url: x.foto })));
  };
  // Hace la acción con el indicador de "subiendo" encendido
  const conIndicador = async (accion) => {
    setSubiendo(true); setAvisoFoto('');
    try { await accion(); } finally { setSubiendo(false); }
  };
  const agregarFoto = (webp) => conIndicador(async () => {
    if (editando) { aplicarGaleria(await agregarFotoProducto(id, webp)); return; }
    // Producto nuevo: si todavía no hay principal, esta pasa a ser la principal (igual que en el servidor)
    if (!fotoNueva) { setFotoNueva(webp); setVistaNueva(URL.createObjectURL(webp)); return; }
    setFotos((l) => [...l, { clave: crypto.randomUUID(), url: URL.createObjectURL(webp), webp }]);
  });
  const borrarFoto = (x) => conIndicador(async () => {
    if (editando) { aplicarGaleria(await borrarFotoGaleria(id, x.clave)); return; }
    URL.revokeObjectURL(x.url);
    setFotos((l) => l.filter((y) => y.clave !== x.clave));
  });
  const moverFoto = (i, dir) => conIndicador(async () => {
    const nueva = [...fotos];
    [nueva[i], nueva[i + dir]] = [nueva[i + dir], nueva[i]];
    if (editando) { aplicarGaleria(await ordenarFotosGaleria(id, nueva.map((x) => x.clave))); return; }
    setFotos(nueva);
  });
  const hacerPrincipal = (x) => conIndicador(async () => {
    if (editando) { aplicarGaleria(await fotoGaleriaAPrincipal(id, x.clave)); return; }
    // Producto nuevo: cambia de lugar con la principal (si había)
    const anterior = fotoNueva;
    setFotoNueva(x.webp);
    setVistaNueva(URL.createObjectURL(x.webp));
    URL.revokeObjectURL(x.url);
    setFotos((l) => (anterior
      ? l.map((y) => (y.clave === x.clave ? { clave: crypto.randomUUID(), url: URL.createObjectURL(anterior), webp: anterior } : y))
      : l.filter((y) => y.clave !== x.clave)));
  });
  const iconoCategoria = cats.find((c) => c.id === Number(f.categoriaId))?.icono;

  if (cargando) return <Cargando />;
  return (
    <Formulario onSubmit={guardar} noValidate>
      <h1>{editando ? 'Editar producto' : 'Nuevo producto'}</h1>

      <div className="caja">
        <h2>Lo básico</h2>
        <label>Nombre del producto
          <input value={f.nombre} onChange={(e) => poner('nombre', e.target.value)} maxLength={80} placeholder="Ej: Torta de mil hojas" />
        </label>
        <label>Categoría
          <select value={f.categoriaId} onChange={(e) => poner('categoriaId', e.target.value)}>
            <option value="">Elige una</option>
            {cats.map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
          </select>
        </label>
        <label>Descripción
          <textarea rows={4} value={f.descripcion} onChange={(e) => poner('descripcion', e.target.value)} maxLength={1000} placeholder="Cuenta qué la hace especial" />
          <span className="contador">{f.descripcion.length}/1000</span>
        </label>
        <div className="marcas">
          <label><input type="checkbox" checked={f.esVegano} onChange={(e) => poner('esVegano', e.target.checked)} />Vegano</label>
          <label><input type="checkbox" checked={f.sinGluten} onChange={(e) => poner('sinGluten', e.target.checked)} />Sin gluten</label>
          <label><input type="checkbox" checked={f.personalizable} onChange={(e) => poner('personalizable', e.target.checked)} />Se puede personalizar</label>
        </div>
        <label style={{ maxWidth: 260 }}>Días de anticipación para pedir
          <input type="number" min={0} max={30} value={f.diasAnticipo} onChange={(e) => poner('diasAnticipo', e.target.value)} />
        </label>
      </div>

      {/* Foto principal: la de las tarjetas y la primera de la galería (sin foto, se ve el dibujo de la categoría) */}
      <div className="caja">
        <h2>Foto principal</h2>
        <SubirFoto actual={editando ? f.foto : vistaNueva} icono={{ carpeta: 'svg-categorias', nombre: iconoCategoria }}
          alElegir={elegirFoto} alQuitar={quitarFoto} texto="Foto principal" />
        {avisoFoto && <p role="status" style={{ margin: 0 }}>{avisoFoto}</p>}
      </div>

      {/* Fotos: hasta 4 más, que se ven en la galería del producto */}
      <div className="caja">
        <h2>Fotos</h2>
        <FotosProducto fotos={fotos} maximo={4} ocupado={subiendo}
          alAgregar={agregarFoto} alBorrar={borrarFoto} alMover={moverFoto} alPrincipal={hacerPrincipal}
          nota={editando ? undefined : 'Hasta 4 fotos más. Se suben al publicar el producto.'} />
      </div>
      <div className="caja">
        <h2>Tamaños y precios</h2>
        {f.tamanos.map((t, i) => (
          <div className="fila" key={t.id || `nuevo-${i}`}>
            <label>Tamaño<input value={t.nombre} onChange={(e) => ponerTamano(i, 'nombre', e.target.value)} maxLength={40} placeholder="15 personas" /></label>
            <label>Porciones<input type="number" min={1} value={t.porciones} onChange={(e) => ponerTamano(i, 'porciones', e.target.value)} /></label>
            <label>Precio<input type="number" min={500} step={10} value={t.precio} onChange={(e) => ponerTamano(i, 'precio', e.target.value)} placeholder="19990" /></label>
            <button type="button" className="quitar" aria-label="Quitar tamaño" disabled={f.tamanos.length === 1}
              onClick={() => poner('tamanos', f.tamanos.filter((_, j) => j !== i))}><Icono nombre="eliminar" tam={20} /></button>
          </div>
        ))}
        {f.tamanos.length < 6 && <Boton variante="texto" onClick={() => poner('tamanos', [...f.tamanos, { ...TAMANO_VACIO }])}>+ Agregar tamaño</Boton>}
      </div>

      <div className="caja">
        <h2>Alérgenos</h2>
        <div className="marcas">
          {alers.map((a) => (
            <label key={a.id}><input type="checkbox" checked={f.alergenos.includes(a.id)} onChange={() => alternarAlergeno(a.id)} />{a.nombre}</label>
          ))}
        </div>
      </div>

      {error && <p role="alert" style={{ color: 'var(--color-error)', fontWeight: 600, margin: 0 }}>{error}</p>}
      <div className="botones">
        <Boton variante="contorno" as={Link} to="/panel/productos">Cancelar</Boton>
        <Boton type="submit" disabled={guardando}>{guardando ? 'Guardando...' : editando ? 'Guardar cambios' : 'Publicar producto'}</Boton>
      </div>
    </Formulario>
  );
}
