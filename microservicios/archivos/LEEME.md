# Microservicio de Archivos (puerto 8084)

Recibe, revisa, guarda y entrega las fotos de los productos y de las pastelerías (la chef y el local).
Las fotos quedan en tu PC, en `3.Proyecto\Archivos`:

```
Archivos\
  productos\<id de la pastelería>\<nombre al azar>.webp
  pastelerias\<id de la pastelería>\<nombre al azar>.webp
```

La web nunca habla directo con este servicio: todo pasa por el BFF (`http://localhost:8080/api/archivos/...`).

## Cómo levantarlo

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto"
docker compose up -d --build archivos catalogo bff
```

## Rutas

| Método | Ruta (por el BFF) | Quién | Qué hace |
|---|---|---|---|
| GET | /api/archivos/productos/{pastelería}/{nombre}.webp | Cualquiera | Entrega la foto de un producto |
| GET | /api/archivos/pastelerias/{pastelería}/{nombre}.webp | Cualquiera | Entrega la foto de la chef o del local |
| PUT | /api/archivos/panel/productos/{id} | Pastelería dueña | Sube o cambia la foto (campo `foto`, multipart) |
| DELETE | /api/archivos/panel/productos/{id} | Pastelería dueña | Quita la foto |
| PUT | /api/archivos/panel/pastelerias/{chef o local} | Pastelería | Sube o cambia la foto de la chef o del local |
| DELETE | /api/archivos/panel/pastelerias/{chef o local} | Pastelería | La quita |

## Cómo se cuida la seguridad

1. **En el navegador** (`web/src/utils/foto.js`): la foto se achica a 1200 píxeles por lado como máximo y se convierte a .webp. Al redibujarla se pierden los datos de la cámara.
2. **En el servidor** (`Webp.java`), sin confiar en la web:
   - solo acepta .webp de hasta 2 MB, entre 200 y 2400 píxeles por lado, sin animación;
   - le quita las partes EXIF y XMP (GPS, modelo del celular) aunque alguien la mande directo a la API;
   - la abre entera con un lector de imágenes: si no se puede leer, no es una foto de verdad y se rechaza.
3. **El nombre lo pone el servidor** (un UUID al azar). Nunca se usa el nombre del archivo subido, así nadie puede escribir fuera de la carpeta ni pisar fotos ajenas.
4. Solo la pastelería dueña puede cambiar las fotos de sus productos. Para otra pastelería, el producto "no existe" (404).
5. Al entregar una foto: `Content-Type: image/webp`, `X-Content-Type-Options: nosniff` y una política que no deja ejecutar nada. El navegador la guarda por un año, porque cada foto nueva tiene un nombre nuevo.
6. Al cambiar o quitar una foto, el archivo anterior se borra.

## Pruebas

```powershell
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\servicios\archivos"
mvn test
```

Usan el perfil `prueba` (Postgres y Redis locales) y fotos de ejemplo en `src/test/resources/fotos`: una con datos de cámara, una PNG, una muy chica, una animada y una falsa.

## Guardar en Supabase Storage (opcional)

Si el `.env` trae `SUPABASE_URL` y `SUPABASE_CLAVE_SECRETA`, los archivos se guardan en Supabase en vez del disco.
Si faltan, todo sigue en la carpeta `archivos` como siempre. Al partir, el log dice dónde está guardando:
`Archivos guardados en: Supabase Storage (...)` o `Archivos guardados en: disco (...)`.

| Qué | Bucket | Cómo se ve |
|---|---|---|
| Fotos de productos, pastelerías y banners | `fotos` (público) | La web pide `/api/archivos/...` y este servicio responde con una redirección a Supabase |
| Documentos y fotos de postulaciones | `postulaciones` (privado, sin políticas) | Nunca hay enlace: este servicio revisa que sea el admin, lo descarga con la clave secreta y se lo entrega |

- La clave secreta solo la tiene este servicio (nunca va al frontend ni a Git).
- La URL tiene que ser `https://<proyecto>.supabase.co`; si no, se usa el disco (así la clave no se manda a otro sitio).
- `banners.json`, `ajuste.json` y el puntero `actual` de la portada se quedan en el disco (son datos chicos de configuración).
- Caddy permite imágenes de `https://*.supabase.co`.

### Pasar las fotos que ya tienes a Supabase (una vez)

```powershell
docker compose run --rm -e SUBIR_A_SUPABASE=si archivos
```

Copia todo lo de la carpeta `archivos` a los buckets y se apaga solo. Al final dice cuántos copió, cuántos ya estaban
y cuántos tuvieron error. Se puede correr de nuevo sin problema: lo que ya está arriba se salta.
Las direcciones guardadas en la base no cambian (siguen siendo `/api/archivos/...`), así que no hay que tocar nada más.
