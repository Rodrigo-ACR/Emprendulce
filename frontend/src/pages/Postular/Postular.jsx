import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import styled from 'styled-components';
import Boton from '../../components/Boton/Boton.jsx';
import Icono from '../../components/Icono/Icono.jsx';
import Cargando from '../../components/Cargando/Cargando.jsx';
import { useSesion } from '../../hooks/useSesion.jsx';
import { api } from '../../services/api.js';
import { miPostulacion } from '../../services/postulaciones.js';
import Formulario from './Formulario.jsx';

const Marco = styled.div`
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: var(--esp-5);
  align-items: start;
  h1 { font-size: var(--tam-xxl); }
  .sub { color: var(--color-texto-suave); margin: 4px 0 var(--esp-4); }
  @media (max-width: 900px) { grid-template-columns: minmax(0, 1fr); h1 { font-size: 32px; } }
`;
const Beneficios = styled.aside`
  background: var(--color-chocolate, #5A3A2E);
  color: var(--color-fondo);
  border-radius: var(--radio-l);
  padding: var(--esp-5);
  display: grid;
  gap: var(--esp-4);
  h2 { color: var(--color-fondo); font-family: var(--fuente-botones); font-size: var(--tam-l); }
  div { display: flex; gap: var(--esp-3); align-items: flex-start; }
  div img { background: var(--color-fondo); border-radius: 50%; padding: 6px; box-sizing: content-box; }
  b { display: block; }
  small { opacity: 0.85; }
`;
const Estado = styled.div`
  background: var(--color-blanco);
  border: 1px solid var(--color-borde);
  border-radius: var(--radio-l);
  padding: var(--esp-6) var(--esp-5);
  display: grid;
  gap: var(--esp-3);
  justify-items: center;
  text-align: center;
  h2 { font-size: var(--tam-xl); }
  p { margin: 0; max-width: 520px; }
  .motivo { background: var(--color-aviso-fondo); border-radius: var(--radio-m); padding: var(--esp-3); font-weight: 600; }
`;

// Por qué postular (al costado del formulario)
const BENEFICIOS = [
  ['tienda', 'Tu vitrina online', 'Sin pagar una página propia.'],
  ['caja', 'App para tu negocio', 'Pedidos, producción e inventario.'],
  ['horno', 'Miga te ayuda', 'Responde a tus clientas y te ordena el día.'],
  ['grafico', 'Solo 10 % de comisión', 'Pagas únicamente cuando vendes.'],
];

export default function Postular() {
  const { usuario, cargando, actualizarUsuario } = useSesion();
  const [mia, setMia] = useState(undefined);       // undefined = cargando, {} = nunca postuló
  const [otraVez, setOtraVez] = useState(false);   // quiere volver a postular después de un rechazo
  const [enviada, setEnviada] = useState(null);    // número de la postulación recién enviada

  // Esta parte trae su última postulación. Si ya la aprobaron, actualiza su sesión para que vea el panel.
  useEffect(() => {
    if (!usuario || usuario.rol !== 'cliente') return;
    miPostulacion()
      .then(async (m) => {
        setMia(m);
        if (m.estado === 'aprobada') {
          try { actualizarUsuario(await api('/usuarios/yo')); } catch { /* lo verá al volver a entrar */ }
        }
      })
      .catch(() => setMia({}));
  }, [usuario, actualizarUsuario]);

  const lado = (
    <Beneficios aria-label="Por qué Emprendulce">
      <h2>¿Por qué Emprendulce?</h2>
      {BENEFICIOS.map(([icono, titulo, texto]) => (
        <div key={titulo}><Icono nombre={icono} tam={24} /><span><b>{titulo}</b><small>{texto}</small></span></div>
      ))}
    </Beneficios>
  );

  // Decide qué mostrar según la sesión y su postulación
  const contenido = () => {
    if (cargando) return <Cargando />;
    if (!usuario) {
      return (
        <Estado>
          <Icono nombre="tienda" tam={72} />
          <h2>Primero, crea tu cuenta</h2>
          <p>Para postular necesitas una cuenta en Emprendulce. Así te avisamos por correo y, si te aprueban, entras directo a tu panel.</p>
          <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap', justifyContent: 'center' }}>
            <Boton as={Link} to="/registro" state={{ volver: '/postula' }} grande>Crear cuenta</Boton>
            <Boton as={Link} to="/ingresar" state={{ volver: '/postula' }} variante="contorno" grande>Ya tengo cuenta</Boton>
          </div>
        </Estado>
      );
    }
    if (usuario.rol === 'pasteleria') {
      return <Estado><Icono nombre="verificado" tam={72} /><h2>Ya tienes tu pastelería</h2><Boton as={Link} to="/panel">Ir a mi panel</Boton></Estado>;
    }
    if (usuario.rol === 'admin') return <Estado><h2>Las cuentas de administración no postulan</h2><Boton as={Link} to="/admin/postulaciones">Revisar postulaciones</Boton></Estado>;
    if (enviada) {
      return (
        <Estado>
          <Icono carpeta="svg-ilustraciones" nombre="pago-exitoso" tam={140} />
          <h2>¡Postulación enviada!</h2>
          <p>Tu número es <b>{enviada}</b>. La revisamos en menos de 48 horas y te avisamos por correo.</p>
          <Boton as={Link} to="/">Volver al inicio</Boton>
        </Estado>
      );
    }
    if (mia === undefined) return <Cargando />;
    if (mia.estado === 'recibida' || mia.estado === 'en_revision') {
      return (
        <Estado>
          <Icono nombre="reloj" tam={72} />
          <h2>Tu postulación está en revisión</h2>
          <p><b>{mia.nombre_pasteleria}</b>, número {mia.numero}. Te respondemos en menos de 48 horas por correo.</p>
        </Estado>
      );
    }
    if (mia.estado === 'aprobada') {
      return (
        <Estado>
          <Icono nombre="trofeo" tam={72} />
          <h2>¡{mia.nombre_pasteleria} ya es parte de Emprendulce!</h2>
          <p>Completa tu tienda, sube tus productos y empieza a vender.</p>
          <Boton as={Link} to="/panel/tienda" grande>Ir a mi panel</Boton>
        </Estado>
      );
    }
    if (mia.estado === 'rechazada' && !otraVez) {
      return (
        <Estado>
          <Icono nombre="info" tam={72} />
          <h2>Esta vez no pudimos aprobar tu postulación</h2>
          <p className="motivo">{mia.motivo_rechazo}</p>
          <p>Puedes corregirlo y volver a postular cuando quieras.</p>
          <Boton onClick={() => setOtraVez(true)}>Postular de nuevo</Boton>
        </Estado>
      );
    }
    return <Formulario usuario={usuario} alEnviar={setEnviada} />;
  };

  return (
    <>
      <h1>Postula tu pastelería</h1>
      <p className="sub" style={{ color: 'var(--color-texto-suave)', margin: '4px 0 24px' }}>Toma unos 5 minutos. Revisamos cada postulación en menos de 48 horas.</p>
      <Marco>
        <div>{contenido()}</div>
        {lado}
      </Marco>
    </>
  );
}
