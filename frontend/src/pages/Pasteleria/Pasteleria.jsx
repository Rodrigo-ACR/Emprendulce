import { useParams, useNavigate } from 'react-router-dom';
import { useCallback, useMemo } from 'react';
import Mapa from '../../components/Mapa/Mapa.jsx';
import styled from 'styled-components';
import Icono from '../../components/Icono/Icono.jsx';
import Imagen from '../../components/Imagen/Imagen.jsx';
import Estrellas from '../../components/Estrellas/Estrellas.jsx';
import Verificado from '../../components/Verificado/Verificado.jsx';
import Grilla from '../../components/Grilla/Grilla.jsx';
import TarjetaProducto from '../../components/TarjetaProducto/TarjetaProducto.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { perfilPasteleria } from '../../services/catalogo.js';
import { pesos } from '../../utils/formato.js';
import ReportarResena from '../../components/ReportarResena/ReportarResena.jsx';
import Avatar from '../../components/Avatar/Avatar.jsx';
import { emocion } from '../../utils/emoticones.js';
import { tema as buscarTema } from '../../styles/temas.js';
import AvisoPasteleria from '../../components/AvisoPasteleria/AvisoPasteleria.jsx';
import RespuestaPasteleria from '../../components/RespuestaPasteleria/RespuestaPasteleria.jsx';
import { estadoAhora } from '../../utils/disponibilidad.js';

const DIAS = ['Domingo', 'Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado'];

// La cabecera toma los colores del tema que eligió la pastelería ($tema)
const Cabecera = styled.section`
  display: grid;
  grid-template-columns: 1fr 320px;
  gap: var(--esp-5);
  background: ${(p) => p.$tema.fondo};
  border: 1px solid var(--color-borde);
  border-top: 8px solid ${(p) => p.$tema.principal};
  border-radius: var(--radio-xl);
  padding: var(--esp-5);
  h1 { font-size: var(--tam-xxl); display: flex; gap: var(--esp-3); align-items: center; flex-wrap: wrap; }
  .datos { display: flex; gap: var(--esp-4); flex-wrap: wrap; color: var(--color-texto-suave); font-size: var(--tam-s); margin: var(--esp-2) 0; }
  .estado { display: inline-flex; align-items: center; gap: 6px; font-weight: 600; font-size: var(--tam-s); }
  .estado i { width: 10px; height: 10px; border-radius: 50%; background: var(--color-texto-suave); }
  .estado.abierta i { background: var(--color-exito); }
  .redes { display: flex; gap: var(--esp-2); flex-wrap: wrap; margin: var(--esp-2) 0; }
  .redes a { display: inline-flex; align-items: center; gap: 6px; padding: 6px 12px; border-radius: var(--radio-pildora); background: var(--color-blanco); border: 1px solid var(--color-borde); color: var(--color-texto); font-weight: 600; font-size: var(--tam-s); text-decoration: none; }
  .redes a:hover { border-color: ${(p) => p.$tema.principal}; }
  .historia { font-family: var(--fuente-destacado); font-style: italic; font-size: var(--tam-l); line-height: 1.5; }
  @media (max-width: 860px) { grid-template-columns: 1fr; h1 { font-size: 32px; } }
`;
const Fotos = styled.div`
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--esp-2);
  figure { margin: 0; aspect-ratio: 1; border-radius: var(--radio-l); overflow: hidden; background: ${(p) => p.$tema.suave}; display: grid; place-items: center; position: relative; }
  figcaption { position: absolute; bottom: 6px; left: 6px; background: rgba(90, 58, 46, 0.85); color: #fff; font-size: var(--tam-xs); padding: 2px 8px; border-radius: var(--radio-pildora); }
`;
const Bloques = styled.div`
  display: grid;
  grid-template-columns: 1fr 300px;
  gap: var(--esp-5);
  margin-top: var(--esp-6);
  align-items: start;
  h2 { font-size: var(--tam-xl); margin-bottom: var(--esp-4); }
  aside { display: grid; gap: var(--esp-4); }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); }
  .caja h3 { font-family: var(--fuente-botones); font-size: var(--tam-m); margin-bottom: var(--esp-2); }
  table { width: 100%; font-size: var(--tam-s); border-collapse: collapse; }
  td { padding: 3px 0; } td:last-child { text-align: right; }
  .resena { border-top: 1px solid var(--color-borde); padding: var(--esp-2) 0; font-size: var(--tam-s); }
  .resena p { margin: 4px 0 0; }
  @media (max-width: 860px) { grid-template-columns: 1fr; }
`;

export default function Pasteleria() {
  const { slug } = useParams();
  const { datos: p, error, cargando, recargar } = useDatos(() => perfilPasteleria(slug), [slug]);
  const ir = useNavigate();
  const navegar = useCallback((ruta) => ir(ruta), [ir]);
  // El punto del local para el mapa (se calcula una vez por pastelería)
  const punto = useMemo(() => (p?.lat != null ? [{ lat: p.lat, lng: p.lng, titulo: p.nombre, detalle: `${p.direccion}, ${p.comuna}` }] : []), [p]);

  if (cargando) return <Cargando />;
  if (error?.estado === 404) return <Estado texto="Esa pastelería no existe o ya no está activa." />;
  if (error) return <Estado texto="No pudimos cargar la pastelería." alReintentar={recargar} />;

  const t = buscarTema(p.tema);
  const ahora = estadoAhora(p.horarios, p.disponibilidad);   // abierto o cerrado en este momento (hora de Chile)
  return (
    <>
      {/* Aviso si está pausada o tiene días cerrados cerca */}
      <div style={{ marginBottom: p.disponibilidad && (p.disponibilidad.pausada || p.disponibilidad.cerrados?.length) ? 'var(--esp-4)' : 0 }}>
        <AvisoPasteleria disponibilidad={p.disponibilidad} />
      </div>
      <Cabecera $tema={t}>
        <div>
          <h1>{p.nombre} {p.verificada && <Verificado />}</h1>
          <Estrellas promedio={p.promedio} total={p.totalResenas} id="perfil" />
          {ahora.texto && <p className={`estado${ahora.abierta ? ' abierta' : ''}`} style={{ margin: 'var(--esp-2) 0 0' }}><i aria-hidden="true" />{ahora.texto}</p>}
          <div className="datos">
            <span>{p.direccion}, {p.comuna}</span>
            <span>Despacho {pesos(p.costoDespacho)}</span>
            {p.nivel && <span>Nivel Merma Cero: {p.nivel}</span>}
          </div>
          {/* Contacto: solo si la pastelería lo puso (se abren en otra pestaña) */}
          {(p.instagram || p.whatsapp) && (
            <div className="redes">
              {p.instagram && /^[A-Za-z0-9._]{1,30}$/.test(p.instagram) && (
                <a href={`https://www.instagram.com/${p.instagram}/`} target="_blank" rel="noopener noreferrer">
                  <Icono carpeta="svg-redes" nombre="instagram" tam={18} />@{p.instagram}
                </a>
              )}
              {p.whatsapp && /^\+569\d{8}$/.test(p.whatsapp) && (
                <a href={`https://wa.me/${p.whatsapp.slice(1)}`} target="_blank" rel="noopener noreferrer">
                  <Icono carpeta="svg-redes" nombre="whatsapp" tam={18} />WhatsApp
                </a>
              )}
            </div>
          )}
          {p.historia && <p className="historia">"{p.historia}"</p>}
        </div>
        {/* Foto de la chef y del local; sin foto subida, un dibujo */}
        <Fotos $tema={t}>
          <figure>{p.fotoChef ? <Imagen src={p.fotoChef} alt="La chef" /> : <Avatar nombre={p.avatarChef || 'chef-mujer'} colores={p.coloresChef} tam={110} alt="" />}<figcaption>La chef</figcaption></figure>
          <figure>{p.fotoLocal ? <Imagen src={p.fotoLocal} alt="El local" /> : <Icono nombre="tienda" tam={90} />}<figcaption>El local</figcaption></figure>
        </Fotos>
      </Cabecera>

      <Bloques>
        <section aria-labelledby="t-prod">
          <h2 id="t-prod">Productos</h2>
          {p.productos.length === 0 ? <Estado texto="Todavía no tiene productos publicados." /> :
            <Grilla $min={210}>{p.productos.map((x) => <TarjetaProducto key={x.id} p={x} />)}</Grilla>}
        </section>
        <aside>
          <div className="caja">
            <h3>Horario</h3>
            <table><tbody>
              {/* De lunes a domingo (en la base el domingo es el 0) */}
              {[...p.horarios].sort((a, b) => ((a.dia + 6) % 7) - ((b.dia + 6) % 7)).map((h) => <tr key={h.dia}><td>{DIAS[h.dia]}</td><td>{h.abre} a {h.cierra}</td></tr>)}
            </tbody></table>
          </div>
          {/* Dónde está: mapa de OpenStreetMap y enlace para llegar */}
          {punto.length > 0 && (
            <div className="caja">
              <h3>Dónde estamos</h3>
              <Mapa puntos={punto} alto={220} zoom={15} alNavegar={navegar} titulo={`Mapa de ${p.nombre}`} />
              <p style={{ fontSize: 14, margin: 'var(--esp-2) 0 0' }}>
                {p.direccion}, {p.comuna}.{' '}
                <a href={`https://www.openstreetmap.org/directions?to=${p.lat}%2C${p.lng}`} target="_blank" rel="noopener noreferrer"
                  style={{ color: 'var(--color-primario)', fontWeight: 600 }}>Cómo llegar</a>
              </p>
            </div>
          )}
          <div className="caja">
            <h3>Reseñas</h3>
            {p.resenas.length === 0 && <p style={{ fontSize: 14, margin: 0 }}>Todavía no tiene reseñas.</p>}
            {p.resenas.map((r, i) => (
              <div className="resena" key={r.id || i}>
                {/* Quién la escribió (avatar y nombre) y la carita según sus estrellas */}
                <div style={{ display: 'flex', alignItems: 'center', gap: 8, marginBottom: 4 }}>
                  <Avatar nombre={r.avatar} colores={r.colores} tam={30} />
                  <b>{r.autora}</b>
                </div>
                <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                  <Estrellas promedio={r.estrellas} id={`r-${i}`} />
                  <Icono carpeta="svg-emoticones" nombre={emocion(r.estrellas).cara} tam={20} />
                  <span style={{ fontSize: 13, fontWeight: 600, color: 'var(--color-texto-suave)' }}>{emocion(r.estrellas).nota}</span>
                </div>
                {/* React escapa el texto: una reseña con <script> se ve como texto */}
                <p>{r.texto}</p>
                <RespuestaPasteleria texto={r.respuesta} nombre={p.nombre} />
                <small style={{ color: 'var(--color-texto-suave)', display: 'flex', justifyContent: 'space-between', gap: 8 }}>
                  <span>{r.fecha}</span><ReportarResena id={r.id} />
                </small>
              </div>
            ))}
          </div>
        </aside>
      </Bloques>
    </>
  );
}
