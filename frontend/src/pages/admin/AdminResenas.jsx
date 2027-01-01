import { useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Estrellas from '../../components/Estrellas/Estrellas.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { resenasReportadas, moderarResena } from '../../services/reportes.js';
import { fechaHoraChile } from '../../utils/fechas.js';

const Marco = styled.div`
  display: grid;
  gap: var(--esp-4);
  h1 { font-size: 30px; }
  .sub { color: var(--color-texto-suave); margin: 0; }
  .lista { display: grid; gap: var(--esp-3); }
  article { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-2); }
  .cabeza { display: flex; justify-content: space-between; gap: var(--esp-2); flex-wrap: wrap; align-items: center; font-size: var(--tam-s); }
  blockquote { margin: 0; padding: var(--esp-2) var(--esp-3); border-left: 3px solid var(--color-borde); font-size: var(--tam-m); }
  .botones { display: flex; gap: var(--esp-2); justify-content: flex-end; flex-wrap: wrap; }
`;

export default function AdminResenas() {
  const { datos, error, cargando, recargar } = useDatos(() => resenasReportadas(), []);
  const [aviso, setAviso] = useState('');
  const [ocupada, setOcupada] = useState(null);

  // Oculta o mantiene la reseña y la saca de la bandeja
  const decidir = async (r, accion) => {
    setOcupada(r.id);
    try {
      await moderarResena(r.id, accion);
      setAviso(accion === 'ocultar' ? `Ocultaste la reseña de ${r.autora}. Ya no cuenta en las estrellas de ${r.pasteleria}.` : `La reseña de ${r.autora} se mantiene publicada.`);
      recargar();
    } catch (e) { setAviso(e.message); }
    setOcupada(null);
  };

  if (cargando && !datos) return <Cargando />;
  if (error) return <Estado texto={error.message} alReintentar={recargar} />;

  return (
    <Marco>
      <div>
        <h1>Moderación de reseñas</h1>
        <p className="sub">Reseñas que las clientas marcaron como inapropiadas. Siguen publicadas hasta que decidas.</p>
      </div>
      {aviso && <p role="status" style={{ margin: 0 }}>{aviso}</p>}
      {datos.length === 0 ? <Estado texto="No hay reseñas reportadas." /> : (
        <div className="lista">
          {datos.map((r) => (
            <article key={r.id}>
              <div className="cabeza">
                <span><b>{r.autora}</b> sobre <Link to={`/p/${r.slug}`} style={{ fontWeight: 600 }}>{r.pasteleria}</Link></span>
                <Chip tipo="aviso">{r.motivo_reporte}</Chip>
              </div>
              <Estrellas promedio={r.estrellas} id={`r-${r.id}`} />
              <blockquote>{r.texto || <i>Sin texto</i>}</blockquote>
              {r.respuesta && <small>Respuesta de la pastelería: {r.respuesta}</small>}
              <small style={{ color: 'var(--color-texto-suave)' }}>Reportada el {fechaHoraChile(r.reportada_en)}</small>
              <div className="botones">
                <Boton variante="contorno" onClick={() => decidir(r, 'mantener')} disabled={ocupada === r.id}>Mantener</Boton>
                <Boton variante="peligro" onClick={() => decidir(r, 'ocultar')} disabled={ocupada === r.id}>Ocultar</Boton>
              </div>
            </article>
          ))}
        </div>
      )}
    </Marco>
  );
}
