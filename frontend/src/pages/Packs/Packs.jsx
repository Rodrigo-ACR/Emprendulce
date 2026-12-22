import { useState } from 'react';
import styled from 'styled-components';
import Grilla from '../../components/Grilla/Grilla.jsx';
import TarjetaPack from '../../components/TarjetaPack/TarjetaPack.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { packsCerca } from '../../services/catalogo.js';

const Cabecera = styled.div`
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: var(--esp-3);
  flex-wrap: wrap;
  margin-bottom: var(--esp-5);
  h1 { font-size: var(--tam-xl); }
  p { margin: 4px 0 0; color: var(--color-texto-suave); }
`;

export default function Packs() {
  const [punto, setPunto] = useState({});        // vacío = plaza de Puente Alto
  const [ubicando, setUbicando] = useState(false);
  const packs = useDatos(() => packsCerca({ ...punto, km: 8 }), [punto.lat, punto.lng]);

  // Pide la ubicación al navegador (solo si la persona acepta) y busca alrededor de ella
  const usarUbicacion = () => {
    if (!navigator.geolocation) return;
    setUbicando(true);
    navigator.geolocation.getCurrentPosition(
      (pos) => { setPunto({ lat: pos.coords.latitude.toFixed(4), lng: pos.coords.longitude.toFixed(4) }); setUbicando(false); },
      () => setUbicando(false),
      { timeout: 8000 }
    );
  };

  return (
    <>
      <Cabecera>
        <div>
          <h1>Packs sorpresa Merma Cero</h1>
          <p>Lo que sobró hoy en las pastelerías, a mitad de precio. Se retira en el local.</p>
        </div>
        <Boton variante="contorno" onClick={usarUbicacion} disabled={ubicando}>
          <Icono nombre="ubicacion" tam={18} />{ubicando ? 'Buscando...' : punto.lat ? 'Usando tu ubicación' : 'Usar mi ubicación'}
        </Boton>
      </Cabecera>
      {packs.cargando && <Cargando texto="Buscando packs cerca..." />}
      {packs.error && <Estado texto="No pudimos cargar los packs." alReintentar={packs.recargar} />}
      {packs.datos?.length === 0 && <Estado icono="galletas" texto="Hoy no quedan packs cerca. Vuelve en la tarde." />}
      {packs.datos?.length > 0 && <Grilla $min={260}>{packs.datos.map((k) => <TarjetaPack key={k.id} k={k} />)}</Grilla>}
    </>
  );
}
