# Imágenes de los correos (Firebase Hosting)

Los correos que manda Brevo traen imágenes (logo, íconos, chef). Gmail y Outlook las bajan desde internet, así que tienen que estar en una dirección **pública y con HTTPS**. `https://localhost` solo existe en tu PC, por eso aquí se publican en Firebase Hosting:

- Plan Spark, gratis: 10 GB de espacio y 360 MB al día de descarga. Las imágenes pesan unos 200 KB en total.
- HTTPS incluido, con certificado de Google.
- Solo se publica `frontend/public/correos/img`: el script las copia a `publico/` y sube esa carpeta. Nada de código ni datos.

## Publicar (o volver a publicar si cambias una imagen)

```
cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\infraestructura\imagenes-correo"
powershell -ExecutionPolicy Bypass -File .\publicar.ps1
cd ..\..
docker compose up -d notificaciones
```

El script lee `FIREBASE_PROJECT_ID` del `.env`, inicia sesión en Firebase (la primera vez abre el navegador), publica y agrega `URL_IMAGENES=https://<proyecto>.web.app/img` al `.env`.

## Cabeceras

Las imágenes salen con caché de 7 días, `nosniff` y una CSP que no deja correr nada (`sandbox`): aunque alguien subiera un archivo raro, no podría ejecutar código.
