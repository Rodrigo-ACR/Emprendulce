import { lazy, Suspense } from 'react';
import { Routes, Route } from 'react-router-dom';
import Layout from './components/Layout/Layout.jsx';
import LayoutPanel from './components/LayoutPanel/LayoutPanel.jsx';
import Cargando from './components/Cargando/Cargando.jsx';
import RutaPrivada from './components/RutaPrivada/RutaPrivada.jsx';

// Cada página se descarga solo cuando se visita (carga más rápida).
const Inicio = lazy(() => import('./pages/Inicio/Inicio.jsx'));
const Resultados = lazy(() => import('./pages/Resultados/Resultados.jsx'));
const Pasteleria = lazy(() => import('./pages/Pasteleria/Pasteleria.jsx'));
const Producto = lazy(() => import('./pages/Producto/Producto.jsx'));
const ProductoAntiguo = lazy(() => import('./pages/Producto/ProductoAntiguo.jsx'));
const Armador = lazy(() => import('./pages/Armador/Armador.jsx'));
const Packs = lazy(() => import('./pages/Packs/Packs.jsx'));
const Carrito = lazy(() => import('./pages/Carrito/Carrito.jsx'));
const Pago = lazy(() => import('./pages/Pago/Pago.jsx'));
const PagoSimulado = lazy(() => import('./pages/Pago/PagoSimulado.jsx'));
const Seguimiento = lazy(() => import('./pages/Seguimiento/Seguimiento.jsx'));
const Ingresar = lazy(() => import('./pages/Ingresar/Ingresar.jsx'));
const Registro = lazy(() => import('./pages/Registro/Registro.jsx'));
const Cuenta = lazy(() => import('./pages/Cuenta/Cuenta.jsx'));
const Postular = lazy(() => import('./pages/Postular/Postular.jsx'));
const Miga = lazy(() => import('./pages/Miga/Miga.jsx'));
const NoEncontrada = lazy(() => import('./pages/NoEncontrada/NoEncontrada.jsx'));
const PanelResumen = lazy(() => import('./pages/panel/PanelResumen.jsx'));
const PanelPedidos = lazy(() => import('./pages/panel/PanelPedidos.jsx'));
const PanelProductos = lazy(() => import('./pages/panel/PanelProductos.jsx'));
const ProductoFormulario = lazy(() => import('./pages/panel/ProductoFormulario.jsx'));
const PanelInventario = lazy(() => import('./pages/panel/PanelInventario.jsx'));
const PanelTienda = lazy(() => import('./pages/panel/PanelTienda.jsx'));
const PanelResenas = lazy(() => import('./pages/panel/PanelResenas.jsx'));
const PanelPacks = lazy(() => import('./pages/panel/PanelPacks.jsx'));
const AdminResumen = lazy(() => import('./pages/admin/AdminResumen.jsx'));
const AdminPostulaciones = lazy(() => import('./pages/admin/AdminPostulaciones.jsx'));
const AdminPastelerias = lazy(() => import('./pages/admin/AdminPastelerias.jsx'));
const AdminResenas = lazy(() => import('./pages/admin/AdminResenas.jsx'));
const AdminReportes = lazy(() => import('./pages/admin/AdminReportes.jsx'));
const AdminPortada = lazy(() => import('./pages/admin/AdminPortada.jsx'));

// Mapa de rutas de la web: qué página se muestra en cada dirección.
// Suspense muestra "Calentando el horno..." mientras se descarga la página pedida.
export default function App() {
  return (
    <Suspense fallback={<Cargando />}>
      <Routes>
        {/* Web de la clienta */}
        <Route element={<Layout />}>
          <Route path="/" element={<Inicio />} />
          <Route path="/buscar" element={<Resultados />} />
          <Route path="/p/:slug" element={<Pasteleria />} />
          {/* Producto con dirección legible, sin id: /p/dona-rosa/galletas-de-avena */}
          <Route path="/p/:slug/:producto" element={<Producto />} />
          {/* Direcciones antiguas con id: se redirigen a la nueva */}
          <Route path="/producto/:id" element={<ProductoAntiguo />} />
          <Route path="/armador" element={<Armador />} />
          <Route path="/packs" element={<Packs />} />
          <Route path="/carrito" element={<Carrito />} />
          <Route path="/ingresar" element={<Ingresar />} />
          <Route path="/registro" element={<Registro />} />
          <Route path="/postula" element={<Postular />} />
          <Route path="/miga" element={<Miga />} />
          <Route element={<RutaPrivada roles={['cliente', 'pasteleria', 'admin']} />}>
            <Route path="/pago" element={<Pago />} />
            <Route path="/pago/simulado" element={<PagoSimulado />} />
            <Route path="/pedido/:codigo" element={<Seguimiento />} />
            <Route path="/cuenta" element={<Cuenta />} />
          </Route>
          <Route path="*" element={<NoEncontrada />} />
        </Route>

        {/* Panel de la pastelería (Producción, Merma Cero y Ganancias viven solo en la app) */}
        <Route element={<RutaPrivada roles={['pasteleria']} />}>
          <Route path="/panel" element={<LayoutPanel tipo="pasteleria" />}>
            <Route index element={<PanelResumen />} />
            <Route path="pedidos" element={<PanelPedidos />} />
            <Route path="productos" element={<PanelProductos />} />
            <Route path="productos/nuevo" element={<ProductoFormulario />} />
            <Route path="productos/:id" element={<ProductoFormulario />} />
            <Route path="inventario" element={<PanelInventario />} />
            <Route path="tienda" element={<PanelTienda />} />
            <Route path="resenas" element={<PanelResenas />} />
            <Route path="packs" element={<PanelPacks />} />
          </Route>
        </Route>

        {/* Super admin */}
        <Route element={<RutaPrivada roles={['admin']} />}>
          <Route path="/admin" element={<LayoutPanel tipo="admin" />}>
            <Route index element={<AdminResumen />} />
            <Route path="postulaciones" element={<AdminPostulaciones />} />
            <Route path="pastelerias" element={<AdminPastelerias />} />
            <Route path="reportes" element={<AdminReportes />} />
            <Route path="resenas" element={<AdminResenas />} />
            <Route path="portada" element={<AdminPortada />} />
          </Route>
        </Route>
      </Routes>
    </Suspense>
  );
}
