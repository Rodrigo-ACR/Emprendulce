# ---------- 1. Construir la web ----------
FROM node:22-alpine AS construir
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
# Vite lee los datos públicos de Firebase desde frontend/.env (solo VITE_..., nada secreto)
RUN npm run build

# ---------- 2. Servir lo construido con nginx (detrás de Caddy) ----------
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=construir /app/dist /usr/share/nginx/html
EXPOSE 80
