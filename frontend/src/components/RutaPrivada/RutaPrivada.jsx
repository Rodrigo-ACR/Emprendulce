import { Navigate, Outlet, useLocation } from 'react-router-dom';
import { useSesion } from '../../hooks/useSesion.jsx';
import Cargando from '../Cargando/Cargando.jsx';

// Deja pasar solo a quien inició sesión y tiene uno de los roles pedidos.
// Ojo: esto es solo comodidad. La seguridad real la pone el BFF,
// que revisa el token y el rol en cada petición.
export default function RutaPrivada({ roles }) {
  const { usuario, cargando } = useSesion();
  const donde = useLocation();
  // 1. Mientras se sabe si hay sesión, muestra la espera.
  // 2. Sin sesión: lo manda a Ingresar y recuerda a dónde quería ir (para volver después).
  // 3. Con sesión pero sin el rol correcto: lo manda al inicio.
  // 4. Todo bien: muestra la página.
  if (cargando) return <Cargando />;
  if (!usuario) return <Navigate to="/ingresar" replace state={{ volver: donde.pathname }} />;
  if (!roles.includes(usuario.rol)) return <Navigate to="/" replace />;
  return <Outlet />;
}
