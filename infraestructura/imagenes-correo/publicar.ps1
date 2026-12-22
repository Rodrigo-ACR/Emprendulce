# =====================================================================
#  Publica las imágenes de los correos en Firebase Hosting (plan Spark, gratis, con HTTPS)
#
#  Por qué: Gmail y Outlook bajan las imágenes del correo desde internet.
#  https://localhost solo existe en tu PC, así que en un correo real de Brevo salían rotas.
#  Con esto quedan en https://<tu-proyecto>.web.app/img/...
#
#  Solo se publica la carpeta frontend\public\correos (las imágenes). Nada más del proyecto.
#  Uso (en PowerShell):
#    cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\infraestructura\imagenes-correo"
#    powershell -ExecutionPolicy Bypass -File .\publicar.ps1
# =====================================================================
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$env_raiz = Join-Path $PSScriptRoot '..\..\.env'

# Esta parte lee el id del proyecto de Firebase desde el .env de la raíz (es un dato público, no una clave)
$linea = Get-Content $env_raiz | Where-Object { $_ -match '^FIREBASE_PROJECT_ID=' } | Select-Object -First 1
$proyecto = ($linea -replace '^FIREBASE_PROJECT_ID=', '').Trim()
if (-not $proyecto) { throw 'Falta FIREBASE_PROJECT_ID en el .env de la raíz.' }
Write-Host "Proyecto de Firebase: $proyecto"

# Esta parte copia las imágenes de frontend\public\correos a la carpeta "publico" (lo único que se sube)
$publico = Join-Path $PSScriptRoot 'publico'
if (Test-Path $publico) { Remove-Item $publico -Recurse -Force }
New-Item -ItemType Directory $publico | Out-Null
Copy-Item (Join-Path $PSScriptRoot '..\..\frontend\public\correos\img') (Join-Path $publico 'img') -Recurse
Write-Host "Imágenes a publicar: $((Get-ChildItem (Join-Path $publico 'img')).Count)"

# En esta parte inicia sesión en Firebase (abre el navegador solo la primera vez)
npx --yes firebase-tools@16.0.1 login

# Esta parte sube las imágenes al Hosting del proyecto
npx --yes firebase-tools@16.0.1 deploy --only hosting --project $proyecto
if ($LASTEXITCODE -ne 0) { throw 'No se pudo publicar. Revisa el mensaje de arriba.' }

# En esta parte guarda la dirección pública en el .env (solo si aún no está)
$url = "https://$proyecto.web.app/img"
$contenido = Get-Content $env_raiz -Raw
if ($contenido -notmatch '(?m)^URL_IMAGENES=') {
    Add-Content $env_raiz "`r`n# Imágenes de los correos, públicas con HTTPS (Firebase Hosting)`r`nURL_IMAGENES=$url"
    Write-Host "Agregué URL_IMAGENES=$url a tu .env"
} else {
    Write-Host "Tu .env ya tiene URL_IMAGENES; revisa que sea $url"
}

# Esta parte revisa que una imagen responda por HTTPS
try {
    $r = Invoke-WebRequest "$url/logo-emprendulce.png" -UseBasicParsing -Method Head
    Write-Host "Prueba: $url/logo-emprendulce.png responde $($r.StatusCode)"
} catch { Write-Host "Aviso: la imagen aún no responde, espera un minuto y prueba en el navegador." }

Write-Host ''
Write-Host 'Ahora reinicia Notificaciones para que use la dirección nueva:'
Write-Host '  cd ..\..'
Write-Host '  docker compose up -d notificaciones'
