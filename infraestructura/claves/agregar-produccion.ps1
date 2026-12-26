# =====================================================================
#  EMPRENDULCE: agrega el microservicio Producción (app de pastelerías) a tu base que ya existe
#
#  Qué hace:
#   1. Si tu .env no tiene PG_CLAVE_PRODUCCION, inventa una clave larga y al azar (32 letras y números).
#   2. Crea en PostgreSQL el usuario ed_produccion con esa clave y corre el archivo 32
#      (tabla de la producción del día y los permisos mínimos del servicio).
#   3. Guarda la clave en el .env (sin tocar las demás).
#   4. Construye y levanta el servicio Producción y el BFF.
#
#  La clave nunca se muestra en pantalla ni pasa por la línea de comandos:
#  va por la entrada estándar del contenedor.
#
#  Uso (en PowerShell, con Docker Desktop abierto):
#    cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto\Emprendulce"
#    powershell -ExecutionPolicy Bypass -File .\infraestructura\claves\agregar-produccion.ps1
#  Se puede correr más de una vez: si la clave ya está en el .env, usa esa.
# =====================================================================
$ErrorActionPreference = 'Continue'
$raiz = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $raiz
$archivoEnv = Join-Path $raiz '.env'
if (-not (Test-Path $archivoEnv)) { throw "No encuentro el .env en $raiz" }

# ---------- Esta parte lee el .env y busca la clave de Producción ----------
$lineas = [System.Collections.Generic.List[string]]::new([System.IO.File]::ReadAllLines($archivoEnv))
function Valor($nombre, $porDefecto) {
    foreach ($l in $lineas) { if ($l -match "^$nombre=(.*)$") { return $Matches[1].Trim() } }
    return $porDefecto
}
$pgUsuario = Valor 'PG_USUARIO' 'emprendulce'
$clave = Valor 'PG_CLAVE_PRODUCCION' ''
$nueva = $false

# ---------- Si no hay clave, inventa una (generador seguro de Windows) ----------
if ([string]::IsNullOrWhiteSpace($clave)) {
    $letras = [char[]]'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    $clave = -join ($bytes | ForEach-Object { $letras[$_ % $letras.Length] })
    $nueva = $true
}
if ($clave -notmatch '^[A-Za-z0-9]+$') { throw 'PG_CLAVE_PRODUCCION del .env tiene caracteres raros: usa solo letras y números.' }
# Docker Compose la lee de aquí mientras el .env todavía no la tenga
$env:PG_CLAVE_PRODUCCION = $clave

# ---------- Esta parte revisa que PostgreSQL esté prendido ----------
Write-Host '1. Revisando que PostgreSQL esté prendido...'
docker compose up -d postgres
for ($i = 0; $i -lt 30; $i++) {
    docker compose exec -T postgres pg_isready -U $pgUsuario -d emprendulce *> $null
    if ($LASTEXITCODE -eq 0) { break }
    Start-Sleep -Seconds 2
}
if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL no responde. Abre Docker Desktop y vuelve a intentar.' }

# ---------- 2. Usuario ed_produccion y archivo 32 ----------
Write-Host '2. PostgreSQL: usuario ed_produccion y tabla de la producción del día...'
$sql = @"
\set ON_ERROR_STOP on
SELECT 'CREATE ROLE ed_produccion LOGIN' WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'ed_produccion') \gexec
ALTER ROLE ed_produccion LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE PASSWORD '$clave';
\i '/docker-entrypoint-initdb.d/32 produccion del dia.sql'
"@
($sql -replace "`r`n", "`n") | docker compose exec -T postgres psql -q -U $pgUsuario -d emprendulce
if ($LASTEXITCODE -ne 0) { throw 'Falló el paso de PostgreSQL (no se cambió el .env). Revisa el mensaje de arriba.' }

# ---------- 3. Guardar la clave en el .env (solo si es nueva) ----------
if ($nueva) {
    Write-Host '3. Guardando la clave en el .env...'
    $i = -1
    for ($k = 0; $k -lt $lineas.Count; $k++) { if ($lineas[$k] -match '^PG_CLAVE_PRODUCCION=') { $i = $k } }
    if ($i -ge 0) { $lineas[$i] = "PG_CLAVE_PRODUCCION=$clave" } else { $lineas.Add("PG_CLAVE_PRODUCCION=$clave") }
    [System.IO.File]::WriteAllLines($archivoEnv, $lineas, (New-Object System.Text.UTF8Encoding($false)))
} else {
    Write-Host '3. La clave ya estaba en el .env: no se cambió.'
}

# ---------- 4. Levantar el servicio y el BFF (que ahora conoce las rutas /api/produccion y /api/merma) ----------
Write-Host '4. Construyendo y levantando Producción y el BFF...'
docker compose up -d --build produccion bff
if ($LASTEXITCODE -ne 0) { throw 'No se pudieron levantar los servicios. Revisa el mensaje de arriba.' }
Write-Host 'Listo: el microservicio Producción quedó funcionando.'
