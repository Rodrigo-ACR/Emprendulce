import { useEffect, useRef, useState } from 'react';
import styled, { css, keyframes } from 'styled-components';
import Boton from '../Boton/Boton.jsx';
import Icono from '../Icono/Icono.jsx';

// Las 6 casillas del código: avanza solo, Borrar retrocede y acepta pegar el código entero.
const temblar = keyframes`25% { transform: translateX(-5px); } 75% { transform: translateX(5px); }`;
const Cajas = styled.div`
  display: flex;
  justify-content: center;
  gap: var(--esp-2);
  margin: var(--esp-3) 0;
  input {
    width: 48px;
    height: 58px;
    text-align: center;
    font-family: var(--fuente-titulos);
    font-size: 26px;
    font-weight: 700;
    border: 2px solid var(--color-borde);
    border-radius: var(--radio-m);
    &:focus { outline: none; border-color: var(--color-primario); box-shadow: var(--foco); }
    @media (max-width: 420px) { width: 40px; height: 50px; font-size: 22px; }
  }
  ${(p) => p.$mal && css`input { border-color: var(--color-error); animation: ${temblar} 0.35s; }`}
`;
const Centro = styled.div`
  text-align: center;
  h2 { font-size: var(--tam-l); margin: var(--esp-2) 0; }
  p { margin: 0; color: var(--color-texto-suave); font-size: var(--tam-s); }
`;
const Pie = styled.div`
  display: flex;
  justify-content: space-between;
  margin-top: var(--esp-3);
`;

// Pantalla del código de verificación.
// Estados: digitos (las 6 casillas), error, confiar (casilla de 30 días) y espera (segundos para reenviar).
export default function CodigoDosPasos({ correoOculto, alVerificar, alCancelar, alReenviar }) {
  const [digitos, setDigitos] = useState(Array(6).fill(''));
  const [error, setError] = useState('');
  const [confiar, setConfiar] = useState(false);
  const [espera, setEspera] = useState(30);
  const refs = useRef([]);

  // Al abrir, el cursor queda en la primera casilla.
  useEffect(() => { refs.current[0]?.focus(); }, []);
  useEffect(() => {
    // Cuenta regresiva de 30 segundos para el botón Reenviar: resta 1 cada segundo.
    if (espera <= 0) return;
    const t = setTimeout(() => setEspera((s) => s - 1), 1000);
    return () => clearTimeout(t);
  }, [espera]);

  // Pone números desde una casilla: sirve al escribir uno o al pegar el código completo.
  // Quita todo lo que no sea número, mueve el cursor a la siguiente casilla y,
  // si se llenaron las 6, revisa el código solo.
  const poner = (desde, texto) => {
    const nums = texto.replace(/\D/g, '').split('');
    const nuevo = [...digitos];
    nums.forEach((n, i) => { if (desde + i < 6) nuevo[desde + i] = n; });
    setDigitos(nuevo);
    setError('');
    refs.current[Math.min(desde + nums.length, 5)]?.focus();
    if (nuevo.every(Boolean)) revisar(nuevo.join(''));
  };

  // Manda el código al servidor. Si está malo, muestra el mensaje (por ejemplo "te quedan 4 intentos"),
  // limpia las casillas y vuelve el cursor a la primera.
  const revisar = async (codigo) => {
    try {
      await alVerificar(codigo, confiar);
    } catch (err) {
      setError(err.message || 'Código incorrecto.');
      setDigitos(Array(6).fill(''));
      refs.current[0]?.focus();
    }
  };

  return (
    <Centro>
      <div style={{ display: 'flex', justifyContent: 'center' }}><Icono nombre="candado" tam={48} /></div>
      <h2>Verificación en dos pasos</h2>
      <p>Te mandamos un código de 6 números a <b>{correoOculto}</b>. Vence en 10 minutos.</p>
      <Cajas $mal={!!error} role="group" aria-label="Código de 6 números">
        {digitos.map((d, i) => (
          <input
            key={i}
            ref={(el) => (refs.current[i] = el)}
            value={d}
            inputMode="numeric"
            autoComplete={i === 0 ? 'one-time-code' : 'off'}
            maxLength={1}
            aria-label={`Número ${i + 1} de 6`}
            onChange={(e) => poner(i, e.target.value)}
            onPaste={(e) => { e.preventDefault(); poner(i, e.clipboardData.getData('text')); }}
            onKeyDown={(e) => {
              // Borrar en una casilla vacía: salta a la anterior
              if (e.key === 'Backspace' && !d && i > 0) refs.current[i - 1]?.focus();
            }}
          />
        ))}
      </Cajas>
      {error && <p role="alert" style={{ color: 'var(--color-error)', fontWeight: 600 }}>{error}</p>}
      <label style={{ display: 'flex', gap: 8, justifyContent: 'center', margin: '12px 0', fontSize: 14 }}>
        <input type="checkbox" checked={confiar} onChange={(e) => setConfiar(e.target.checked)} />
        Confiar en este dispositivo por 30 días
      </label>
      <Boton ancho grande onClick={() => revisar(digitos.join(''))} disabled={!digitos.every(Boolean)}>Verificar</Boton>
      <Pie>
        <Boton variante="texto" disabled={espera > 0} onClick={() => { setEspera(30); alReenviar?.(); }}>
          {espera > 0 ? `Reenviar en ${espera} s` : 'Reenviar código'}
        </Boton>
        <Boton variante="texto" onClick={alCancelar}>Cancelar</Boton>
      </Pie>
    </Centro>
  );
}
