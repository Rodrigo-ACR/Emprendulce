import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import './styles/global.css';
import App from './App.jsx';
import { ProveedorSesion } from './hooks/useSesion.jsx';
import { ProveedorCarrito } from './hooks/useCarrito.jsx';
import { ProveedorFavoritos } from './hooks/useFavoritos.jsx';

// Punto de partida de la web: monta la app dentro del <div id="root"> de index.html.
// BrowserRouter maneja las rutas (/, /ingresar...) y ProveedorSesion comparte quién inició sesión con toda la app.
createRoot(document.getElementById('root')).render(
  <StrictMode>
    <BrowserRouter>
      <ProveedorSesion>
        <ProveedorCarrito>
          {/* Favoritos: los corazones de los productos, en toda la web */}
          <ProveedorFavoritos>
            <App />
          </ProveedorFavoritos>
        </ProveedorCarrito>
      </ProveedorSesion>
    </BrowserRouter>
  </StrictMode>
);
