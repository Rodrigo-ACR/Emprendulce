import { useState } from 'react';
import styled from 'styled-components';
import Icono from '../Icono/Icono.jsx';

// Papelito: una receta que se ve como una ficha de papel con renglones y un trozo de cinta arriba.
const Hoja = styled.article`
  position: relative;
  background-color: #fffdf6;
  background-image:
    linear-gradient(90deg, transparent 38px, rgba(232, 112, 138, 0.45) 38px, rgba(232, 112, 138, 0.45) 40px, transparent 40px),
    repeating-linear-gradient(180deg, transparent 0, transparent 27px, rgba(124, 198, 176, 0.35) 27px, rgba(124, 198, 176, 0.35) 28px);
  border: 1px solid #eadfcf;
  border-radius: 6px;
  box-shadow: 0 6px 18px rgba(90, 58, 46, 0.12);
  padding: var(--esp-5) var(--esp-4) var(--esp-4) 56px;
  transform: rotate(-0.6deg);
  line-height: 28px;
  &::before {   /* la cinta */
    content: '';
    position: absolute;
    top: -12px;
    left: 50%;
    width: 110px;
    height: 26px;
    transform: translateX(-50%) rotate(2deg);
    background: rgba(244, 201, 93, 0.6);
    border-radius: 3px;
  }
  h3 { font-family: var(--fuente-destacado); font-size: var(--tam-xl); line-height: 1.2; margin-bottom: var(--esp-2); }
  h4 { font-family: var(--fuente-botones); font-size: var(--tam-m); margin: var(--esp-3) 0 0; }
  ul, ol { margin: 0; padding-left: var(--esp-4); }
  ul { list-style: none; padding-left: 0; }
  li label { display: flex; gap: var(--esp-2); align-items: flex-start; cursor: pointer; }
  li input { margin-top: 8px; accent-color: var(--color-primario); flex: none; }
  li.hecho label span { text-decoration: line-through; color: var(--color-texto-suave); }
  .datos { display: flex; flex-wrap: wrap; gap: var(--esp-2) var(--esp-4); font-size: var(--tam-s); color: var(--color-texto-suave); line-height: 1.4; }
  .alergenos { display: flex; gap: var(--esp-2); align-items: center; margin-top: var(--esp-3); background: var(--color-aviso-fondo); border-radius: var(--radio-s); padding: 4px 10px; font-size: var(--tam-s); line-height: 1.5; }
  .acciones { display: flex; justify-content: flex-end; margin-top: var(--esp-2); }
  .acciones button { border: none; background: none; color: var(--color-primario); font-weight: 600; font-size: var(--tam-s); }
  @media (max-width: 520px) { padding-left: 48px; background-image:
    linear-gradient(90deg, transparent 30px, rgba(232, 112, 138, 0.45) 30px, rgba(232, 112, 138, 0.45) 32px, transparent 32px),
    repeating-linear-gradient(180deg, transparent 0, transparent 27px, rgba(124, 198, 176, 0.35) 27px, rgba(124, 198, 176, 0.35) 28px); }
`;

/**
 * Muestra una receta del recetario de Miga.
 * receta: { titulo, porciones, tiempo, dificultad, ingredientes: [], pasos: [], alergenos }
 */
export default function Papelito({ receta }) {
  const [marcados, setMarcados] = useState([]);   // ingredientes que ya tiene (para ir tachando)
  const [copiado, setCopiado] = useState(false);

  // Marca o desmarca un ingrediente
  const marcar = (i) => setMarcados((m) => (m.includes(i) ? m.filter((x) => x !== i) : [...m, i]));

  // Copia la lista de ingredientes (para pegarla en las notas o mandarla por mensaje)
  const copiar = async () => {
    try {
      await navigator.clipboard.writeText(`${receta.titulo}\n${receta.ingredientes.map((x) => `- ${x}`).join('\n')}`);
      setCopiado(true);
      setTimeout(() => setCopiado(false), 2000);
    } catch { /* si el navegador no deja copiar, no pasa nada */ }
  };

  return (
    <Hoja aria-label={`Receta de ${receta.titulo}`}>
      <h3>{receta.titulo}</h3>
      <div className="datos">
        {receta.porciones && <span>Porciones: {receta.porciones}</span>}
        {receta.tiempo && <span>Tiempo: {receta.tiempo}</span>}
        {receta.dificultad && <span>Dificultad: {receta.dificultad}</span>}
      </div>

      <h4>Ingredientes</h4>
      <ul>
        {receta.ingredientes.map((x, i) => (
          <li key={i} className={marcados.includes(i) ? 'hecho' : ''}>
            <label><input type="checkbox" checked={marcados.includes(i)} onChange={() => marcar(i)} /><span>{x}</span></label>
          </li>
        ))}
      </ul>

      <h4>Preparación</h4>
      <ol>{receta.pasos.map((p, i) => <li key={i}>{p}</li>)}</ol>

      {receta.alergenos && <p className="alergenos"><Icono nombre="alerta" tam={18} />Contiene: {receta.alergenos}</p>}
      <div className="acciones"><button type="button" onClick={copiar}>{copiado ? 'Ingredientes copiados' : 'Copiar ingredientes'}</button></div>
    </Hoja>
  );
}
