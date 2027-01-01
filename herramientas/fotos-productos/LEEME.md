# Fotos de productos en lote

Sube muchas fotos de una vez y las vincula con sus productos, igual que si se subieran una por una desde el panel web:
.webp de máximo 1200 px, sin datos GPS ni de la cámara, con nombre al azar, en Supabase (o en `archivos\` si Supabase no está configurado).

Necesita Docker arriba. No hay que instalar nada más: la conversión corre en un contenedor de Python que se borra solo.

## 1. La lista

Desde la carpeta `Emprendulce`:

```powershell
.\herramientas\fotos-productos\fotos.ps1 lista
```

Muestra los productos sin foto y deja la lista completa en `herramientas\fotos-productos\fotos-para-subir\lista-fotos.csv` (se abre con Excel). Además abre esa carpeta.

## 2. Las imágenes

Guarda cada imagen en `fotos-para-subir\` con el nombre de la columna **archivo** y su extensión (.jpg, .png o .webp):

| Archivo | Queda como |
|---|---|
| `dona-rosa__torta-tres-leches.jpg` | foto principal (si el producto no tenía; si ya tenía, pasa a extra) |
| `dona-rosa__torta-tres-leches-2.jpg` ... `-5.jpg` | fotos extra (máximo 4 por producto) |

Mínimo 200 x 200 píxeles. Usa fotos propias o con permiso para usarlas.

## 3. Subir

```powershell
.\herramientas\fotos-productos\fotos.ps1 subir
```

1. Convierte las imágenes a .webp y las deja en `archivos\productos\<id de la pastelería>\`.
2. Si Supabase está configurado, las sube con el copiador del servicio de Archivos (`SUBIR_A_SUPABASE=si`). Si el proyecto de Supabase está pausado, reactívalo antes.
3. Recién entonces las vincula en la base (`fotos.sql`, en una sola transacción). Si algo falla antes, no se vincula nada.
4. Mueve los originales usados a `fotos-para-subir\subidas\`.

Las que tengan un nombre que no calza, un formato raro o sean muy chicas quedan en la carpeta y se avisa el motivo.

## Archivos

- `fotos.ps1`: coordina los pasos.
- `lista.sql`: arma la lista (se corre dentro del contenedor de PostgreSQL).
- `preparar.py`: convierte las imágenes y escribe `fotos.sql`.
- `fotos-para-subir\`: tus imágenes; no se sube a GitHub.
