<#
  Fotos de productos en lote (Emprendulce)

  Uso, desde la carpeta Emprendulce (con Docker arriba):
    .\herramientas\fotos-productos\fotos.ps1 lista    # 1. arma la lista de productos y el nombre de cada foto
    .\herramientas\fotos-productos\fotos.ps1 subir    # 2. convierte, sube a Supabase y vincula

  Las imágenes van en herramientas\fotos-productos\fotos-para-subir\ (esa carpeta no se sube a GitHub).
  Nombre de cada imagen: el de la columna "archivo" de la lista, con .jpg, .png o .webp.
  Fotos extra del mismo producto: -2, -3, -4 y -5 al final (máximo 4 extra).
#>
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [ValidateSet('lista', 'subir')]
    [string]$Paso
)
$ErrorActionPreference = 'Stop'

# ---------- Carpetas ----------
$aqui    = $PSScriptRoot
$raiz    = (Resolve-Path (Join-Path $aqui '..\..')).Path          # carpeta Emprendulce
$carpeta = Join-Path $aqui 'fotos-para-subir'                     # donde van las imágenes
$lista   = Join-Path $carpeta 'lista-fotos.csv'
New-Item -ItemType Directory -Force -Path $carpeta | Out-Null
Set-Location $raiz

# Revisa que un comando de Docker haya salido bien; si no, para todo con el mensaje
function Revisar([string]$mensaje) {
    if ($LASTEXITCODE -ne 0) { throw $mensaje }
}

# ---------- Paso 1: la lista ----------
if ($Paso -eq 'lista') {
    Write-Host 'Leyendo los productos de la base...'
    # El SQL se copia al contenedor y se corre con -f (así no se estropean las tildes)
    docker compose cp (Join-Path $aqui 'lista.sql') postgres:/tmp/lista-fotos.sql
    Revisar 'No pude copiar el SQL al contenedor. ¿Está Docker arriba?'
    docker compose exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -q -U "$POSTGRES_USER" -d emprendulce -f /tmp/lista-fotos.sql'
    Revisar 'No pude leer los productos.'
    docker compose cp postgres:/tmp/lista-fotos.csv $lista
    Revisar 'No pude traer la lista.'

    # Le pone la marca UTF-8 para que Excel muestre bien las tildes y la ñ
    $texto = [IO.File]::ReadAllText($lista, [Text.Encoding]::UTF8)
    [IO.File]::WriteAllText($lista, $texto, (New-Object Text.UTF8Encoding $true))

    $filas = Import-Csv $lista
    $sinFoto = @($filas | Where-Object { $_.tiene_foto -eq 'no' })
    Write-Host ''
    Write-Host "Productos: $($filas.Count). Sin foto: $($sinFoto.Count)." -ForegroundColor Green
    $sinFoto | Select-Object pasteleria, producto, archivo | Format-Table -AutoSize
    Write-Host "La lista completa quedó en: $lista"
    Write-Host 'Guarda cada imagen en esa misma carpeta con el nombre de la columna "archivo" (por ejemplo dona-rosa__torta-tres-leches.jpg).'
    Write-Host 'Después corre:  .\herramientas\fotos-productos\fotos.ps1 subir'
    Start-Process $carpeta
    return
}

# ---------- Paso 2: subir ----------
if (-not (Test-Path $lista)) { throw 'Primero corre:  .\herramientas\fotos-productos\fotos.ps1 lista' }

# 2a. Convierte las imágenes en un contenedor de Python (no hay que instalar nada en el PC)
Write-Host 'Convirtiendo las imágenes a .webp...'
docker run --rm `
    -v "${carpeta}:/fotos" `
    -v "$(Join-Path $raiz 'archivos'):/datos" `
    -v "${aqui}:/herramienta:ro" `
    python:3.13-slim sh -c "pip install -q --disable-pip-version-check --root-user-action=ignore pillow && python /herramienta/preparar.py"
if ($LASTEXITCODE -eq 2) { throw 'No quedó ninguna imagen lista: revisa los nombres con la lista.' }
Revisar 'Falló la conversión de las imágenes.'

# 2b. Si Supabase está configurado, sube los .webp nuevos con el copiador del servicio de Archivos
$conSupabase = Select-String -Path (Join-Path $raiz '.env') -Pattern '^SUPABASE_URL=.+' -Quiet
if ($conSupabase) {
    Write-Host 'Subiendo a Supabase (si el proyecto está pausado, reactívalo antes en supabase.com)...'
    docker compose run --rm -e SUBIR_A_SUPABASE=si archivos
    Revisar 'No se pudieron subir a Supabase. Las fotos NO se vincularon todavía: arregla y vuelve a correr "subir".'
}

# 2c. Vincula las fotos con los productos (recién ahora, para que nunca apunten a una foto que no está)
Write-Host 'Vinculando las fotos con los productos...'
docker compose cp (Join-Path $carpeta 'fotos.sql') postgres:/tmp/fotos.sql
Revisar 'No pude copiar fotos.sql al contenedor.'
docker compose exec -T postgres sh -c 'psql -v ON_ERROR_STOP=1 -q -U "$POSTGRES_USER" -d emprendulce -f /tmp/fotos.sql'
Revisar 'No se pudieron vincular las fotos (no se cambió nada en la base).'

# 2d. Mueve los originales usados a "subidas", para no subirlos dos veces
$subidas = Join-Path $carpeta 'subidas'
New-Item -ItemType Directory -Force -Path $subidas | Out-Null
Get-Content (Join-Path $carpeta 'procesadas.txt') -Encoding UTF8 | Where-Object { $_ } | ForEach-Object {
    Move-Item -LiteralPath (Join-Path $carpeta $_) -Destination $subidas -Force
}
Write-Host ''
Write-Host 'Listo: recarga la web (Ctrl+F5) o abre la app para ver las fotos.' -ForegroundColor Green
Write-Host 'Para ver qué productos siguen sin foto, vuelve a correr "lista".'
