import { useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../Boton/Boton.jsx';
import Modal from '../Modal/Modal.jsx';
import { useSesion } from '../../hooks/useSesion.jsx';
import { reportarResena } from '../../services/reportes.js';

// Mismos motivos que acepta el servidor
const MOTIVOS = ['Lenguaje ofensivo', 'Publicidad', 'No es del producto', 'Posible reseña falsa', 'Datos personales', 'Otro'];

const Enlace = styled.button`
  border: none;
  background: none;
  padding: 0;
  font-size: var(--tam-xs);
  color: var(--color-texto-suave);
  text-decoration: underline;
  cursor: pointer;
`;
const Opciones = styled.div`
  display: grid;
  gap: var(--esp-2);
  text-align: left;
  label { display: flex; gap: var(--esp-2); align-items: center; border: 1.5px solid var(--color-borde); border-radius: var(--radio-m); padding: 10px 12px; cursor: pointer; }
  label:has(input:checked) { border-color: var(--color-primario); background: #fff5f7; }
  input { accent-color: var(--color-primario); }
`;

/**
 * Enlace "Reportar" debajo de una reseña. Abre una ventanita para elegir el motivo.
 * Reportar no esconde la reseña: la marca para que el equipo de Emprendulce la revise.
 */
export default function ReportarResena({ id }) {
  const { usuario } = useSesion();
  const [abierto, setAbierto] = useState(false);
  const [motivo, setMotivo] = useState('');
  const [estado, setEstado] = useState('');      // '' | 'enviando' | 'listo' | mensaje de error
  if (!id) return null;

  // Envía el reporte
  const enviar = async () => {
    setEstado('enviando');
    try { await reportarResena(id, motivo); setEstado('listo'); }
    catch (e) { setEstado(e.message); }
  };

  return (
    <>
      <Enlace type="button" onClick={() => { setAbierto(true); setEstado(''); setMotivo(''); }}>Reportar</Enlace>
      <Modal abierto={abierto} alCerrar={() => setAbierto(false)} titulo="Reportar reseña">
        <div style={{ display: 'grid', gap: 12, textAlign: 'center' }}>
          <h2 style={{ fontSize: 22 }}>Reportar reseña</h2>
          {!usuario ? (
            <>
              <p style={{ margin: 0 }}>Para reportar una reseña, ingresa a tu cuenta.</p>
              <Boton as={Link} to="/ingresar">Ingresar</Boton>
            </>
          ) : estado === 'listo' ? (
            <>
              <p style={{ margin: 0 }}>Gracias. El equipo de Emprendulce la va a revisar.</p>
              <Boton onClick={() => setAbierto(false)}>Cerrar</Boton>
            </>
          ) : (
            <>
              <p style={{ margin: 0, color: 'var(--color-texto-suave)' }}>¿Qué tiene de malo esta reseña?</p>
              <Opciones role="radiogroup">
                {MOTIVOS.map((m) => <label key={m}><input type="radio" name="motivo" checked={motivo === m} onChange={() => setMotivo(m)} />{m}</label>)}
              </Opciones>
              {estado && estado !== 'enviando' && <p role="alert" style={{ margin: 0, color: 'var(--color-error)', fontWeight: 600 }}>{estado}</p>}
              <Boton ancho onClick={enviar} disabled={!motivo || estado === 'enviando'}>{estado === 'enviando' ? 'Enviando...' : 'Enviar reporte'}</Boton>
            </>
          )}
        </div>
      </Modal>
    </>
  );
}
