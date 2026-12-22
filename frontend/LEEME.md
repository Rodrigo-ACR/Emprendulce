# Emprendulce, web

React 19 + Vite + styled-components. Fuentes guardadas en el proyecto con Fontsource y Firebase solo para Auth (plan Spark).

## Correr en tu PC

1. Instala Node.js 22 LTS: https://nodejs.org/
2. En esta carpeta:

```
npm install
copy .env.ejemplo .env
npm run dev
```

3. Abre http://localhost:5173

Sin Firebase configurado la web abre igual; solo el ingreso avisa que falta el `.env`.

## Carpetas

| Carpeta | Qué va |
|---|---|
| `src/assets/svg/` | Todos los SVG por tipo: avatares, categorías, emoticones, flechas, íconos, ilustraciones, logos, redes |
| `src/assets/img/` | Imágenes .webp propias de la web (las de productos vienen del servicio de Archivos) |
| `src/styles/` | `colores.css`, `tipografia.css`, `espaciado.css` y `global.css`, que los junta |
| `src/components/` | Una carpeta por componente: Boton, Icono, Estrellas, Modal, Imagen, Navbar, Footer, Layout, LayoutPanel, RutaPrivada, CodigoDosPasos, Cargando |
| `src/pages/` | Una carpeta por página; `panel/` para la pastelería y `admin/` para el super admin |
| `src/services/` | `firebase.js` y `api.js` (todas las llamadas al BFF) |
| `src/hooks/` | `useSesion` (ingreso, rol y verificación en dos pasos) |
| `src/utils/` | RUT, pesos chilenos, color de estrellas, correo oculto |

## Reglas

- Ningún color, tamaño ni fuente escrito a mano: siempre `var(--...)` de los archivos de `styles/`.
- Íconos con `<Icono carpeta="svg-iconos" nombre="carrito" />`; nunca emojis.
- Imágenes con `<Imagen />`, que las carga solo cuando se ven.
- Nada de `dangerouslySetInnerHTML`. Los tokens no se guardan en `localStorage`.

## Seguridad

- `api.js` pone el token de Firebase en cada llamada y corta las que demoran más de 15 s.
- `RutaPrivada` esconde páginas según el rol, pero quien manda es el BFF.
- `nginx.conf` agrega cabeceras de seguridad (CSP, X-Frame-Options, nosniff).
