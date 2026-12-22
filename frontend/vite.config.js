import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Modo desarrollo (npm run dev, http://localhost:5173):
// todo lo que empiece con /api va al BFF, que es el único con el que habla la web.
// Así el navegador no ve otra dirección y no hay problemas de CORS.
// En modo completo (https://localhost) esto no se usa: Caddy hace lo mismo con HTTPS.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': { target: process.env.VITE_BFF || 'http://localhost:8080', changeOrigin: true },
    },
  },
  // Sin mapas de código en lo construido: no se regala el código fuente
  build: { sourcemap: false },
});
