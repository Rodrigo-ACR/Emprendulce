import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Chip from '../../components/Chip/Chip.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import Estado from '../../components/Estado/Estado.jsx';
import { useDatos } from '../../hooks/useDatos.js';
import { useSesion } from '../../hooks/useSesion.jsx';
import { miCuenta } from '../../services/bff.js';
import { api } from '../../services/api.js';
import { pesos } from '../../utils/formato.js';
import MisDatos from './MisDatos.jsx';
import MisFavoritos from './MisFavoritos.jsx';
import { fechaChile } from '../../utils/fechas.js';

const Marco = styled.div`
  max-width: 860px;
  margin: 0 auto;
  display: grid;
  gap: var(--esp-4);
  h1 { font-size: var(--tam-xl); }
  .pestanas { display: flex; gap: var(--esp-2); border-bottom: 2px solid var(--color-borde); }
  .pestanas button { border: none; background: none; padding: var(--esp-2) var(--esp-3); font-family: var(--fuente-botones); font-weight: 600; border-bottom: 3px solid transparent; margin-bottom: -2px; }
  .pestanas button[aria-selected='true'] { border-color: var(--color-primario); color: var(--color-primario); }
  .caja { background: var(--color-blanco); border: 1px solid var(--color-borde); border-radius: var(--radio-l); padding: var(--esp-4); display: grid; gap: var(--esp-3); }
  .pedido { display: flex; justify-content: space-between; gap: var(--esp-3); align-items: center; padding: var(--esp-3) 0; border-top: 1px solid var(--color-borde); flex-wrap: wrap; }
  .ajuste { display: flex; justify-content: space-between; gap: var(--esp-3); align-items: center; }
  .ajuste small { display: block; color: var(--color-texto-suave); }
`;
// Interruptor accesible
const Interruptor = styled.button`
  width: 48px; height: 26px; border-radius: 13px; border: none; position: relative; flex: none;
  background: ${(p) => (p['aria-checked'] ? 'var(--color-exito)' : 'var(--color-borde)')};
  &::after { content: ''; position: absolute; top: 3px; left: ${(p) => (p['aria-checked'] ? '25px' : '3px')}; width: 20px; height: 20px; border-radius: 50%; background: #fff; transition: left 0.15s; }
  &:disabled { opacity: 0.6; }
`;

const ESTADOS = { pagado: 'Pagado', aceptado: 'Aceptado', preparando: 'Preparando', listo: 'Listo', en_camino: 'En camino', entregado: 'Entregado', cancelado: 'Cancelado' };

export default function Cuenta() {
  const { usuario, salir, actualizarUsuario } = useSesion();
  const ir = useNavigate();
  // La pestaña puede venir en la dirección (por ejemplo /cuenta?pestana=favoritos, desde el menú de arriba)
  const [params] = useSearchParams();
  const [pestana, setPestana] = useState(['pedidos', 'favoritos', 'datos', 'seguridad'].includes(params.get('pestana')) ? params.get('pestana') : 'pedidos');
  // Si cambia la dirección estando ya en Mi cuenta (otro clic en el menú), cambia la pestaña también
  useEffect(() => {
    const p = params.get('pestana');
    if (['pedidos', 'favoritos', 'datos', 'seguridad'].includes(p)) setPestana(p);
  }, [params]);
  // Una sola llamada al BFF: mis datos, mis pedidos y mi postulación
  const cuenta = useDatos(() => miCuenta(), []);
  const pedidos = { datos: cuenta.datos?.pedidos, cargando: cuenta.cargando, error: cuenta.error || (cuenta.datos && !cuenta.datos.pedidos ? true : null), recargar: cuenta.recargar };
  const postulacion = cuenta.datos?.postulacion;
  const [aviso, setAviso] = useState('');

  // Activa o apaga los dos pasos (las pastelerías no pueden apagarlos: el servidor también lo impide)
  const cambiarDosPasos = async () => {
    try {
      const u = await api('/usuarios/yo/dos-pasos', { metodo: 'PATCH', cuerpo: { activa: !usuario.dosPasosActiva } });
      actualizarUsuario(u);
      setAviso(u.dosPasosActiva ? 'Activaste la verificación en dos pasos. Te mandamos un correo de aviso.' : 'Desactivaste la verificación en dos pasos.');
    } catch (e) { setAviso(e.message); }
  };
  // Quita la confianza a todos los dispositivos
  const cerrarOtras = async () => {
    try { const r = await api('/usuarios/yo/cerrar-sesiones', { metodo: 'POST' }); setAviso(r.cerradas > 0
      ? `Cerramos ${r.cerradas} sesión(es) abierta(s) en otros lados. Los dispositivos de confianza volverán a pedir el código.`
      : 'No había otras sesiones abiertas. Los dispositivos de confianza volverán a pedir el código.'); }
    catch (e) { setAviso(e.message); }
  };

  return (
    <Marco>
      <h1>Hola, {usuario.nombre.split(' ')[0]}</h1>
      <div className="pestanas" role="tablist">
        <button role="tab" aria-selected={pestana === 'pedidos'} onClick={() => setPestana('pedidos')}>Mis pedidos</button>
        <button role="tab" aria-selected={pestana === 'favoritos'} onClick={() => setPestana('favoritos')}>Favoritos</button>
        <button role="tab" aria-selected={pestana === 'datos'} onClick={() => setPestana('datos')}>Mis datos</button>
        <button role="tab" aria-selected={pestana === 'seguridad'} onClick={() => setPestana('seguridad')}>Seguridad</button>
      </div>

      {/* Mis datos: nombre, RUT, celular, correo y direcciones guardadas */}
      {pestana === 'datos' && <div role="tabpanel"><MisDatos /></div>}
      {/* Favoritos: los productos guardados con el corazón */}
      {pestana === 'favoritos' && <div role="tabpanel"><MisFavoritos /></div>}

      {pestana === 'pedidos' && (
        <div className="caja" role="tabpanel">
          {/* Si postuló una pastelería, se muestra cómo va */}
          {postulacion?.estado && (
            <Link className="pedido" to="/postula">
              <span><b>Postulación {postulacion.numero}</b> de {postulacion.nombre_pasteleria}</span>
              <Chip tipo={postulacion.estado === 'rechazada' ? 'aviso' : 'normal'}>{ {recibida: 'En revisión', en_revision: 'En revisión', aprobada: 'Aprobada', rechazada: 'Rechazada'}[postulacion.estado] }</Chip>
            </Link>
          )}
          {pedidos.cargando && <Cargando texto="Buscando tus pedidos..." />}
          {pedidos.error && <Estado texto="No pudimos cargar tus pedidos." alReintentar={pedidos.recargar} />}
          {pedidos.datos?.length === 0 && <Estado texto="Todavía no tienes pedidos." />}
          {pedidos.datos?.map((p) => (
            <Link className="pedido" key={p.codigo} to={`/pedido/${p.codigo}`}>
              <span><b>{p.codigo}</b> en {p.pasteleria}<br /><small>{fechaChile(p.creado_en)}, {p.productos} producto(s)</small></span>
              <span style={{ display: 'flex', gap: 12, alignItems: 'center' }}><Chip tipo={p.estado === 'cancelado' ? 'aviso' : 'normal'}>{ESTADOS[p.estado]}</Chip><b>{pesos(p.total)}</b></span>
            </Link>
          ))}
        </div>
      )}

      {pestana === 'seguridad' && (
        <div className="caja" role="tabpanel">
          <div className="ajuste">
            <span>Verificación en dos pasos<small>{usuario.rol === 'cliente' ? 'Te pedimos un código al entrar desde un dispositivo nuevo.' : 'Obligatoria para pastelerías y administradores.'}</small></span>
            <Interruptor type="button" role="switch" aria-checked={usuario.dosPasosActiva || usuario.rol !== 'cliente'} aria-label="Verificación en dos pasos"
              onClick={cambiarDosPasos} disabled={usuario.rol !== 'cliente'} />
          </div>
          <div className="ajuste">
            <span>Dispositivos de confianza<small>Hace que todos vuelvan a pedir el código.</small></span>
            <Boton variante="contorno" onClick={cerrarOtras}>Cerrar las otras</Boton>
          </div>
          <div className="ajuste"><span>Cerrar sesión en este navegador</span><Boton variante="peligro" onClick={async () => { await salir(); ir('/'); }}>Cerrar sesión</Boton></div>
          {aviso && <p role="status" style={{ margin: 0 }}>{aviso}</p>}
        </div>
      )}
    </Marco>
  );
}
