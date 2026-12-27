# =====================================================================
#  EMPRENDULCE: claves nuevas y un usuario de base de datos por microservicio
#  (hallazgo 6 de la auditoría)
#
#  Qué hace:
#   1. Inventa claves largas y al azar (32 letras y números), distintas para:
#      PostgreSQL (dueña), MongoDB, Redis y un usuario de PostgreSQL por microservicio.
#   2. Aplica en PostgreSQL la migración 11 (pagos seguros) y crea los usuarios por servicio
#      con solo sus permisos (base-de-datos/postgres/roles/permisos.sql).
#   3. Cambia la clave DENTRO de PostgreSQL y de MongoDB (si no, siguen con la antigua).
#   4. Guarda todo en el .env (sin las variables MINIO que no se usaban) y deja que solo tu
#      usuario de Windows pueda leerlo.
#   5. Reinicia todo con las claves nuevas (Redis toma la suya al reiniciar).
#
#  Las claves nunca se muestran en pantalla ni pasan por la línea de comandos:
#  van por la entrada estándar de cada contenedor.
#
#  Uso (en PowerShell, con Docker Desktop abierto):
#    cd "E:\3. Proyectos\4.Proyecto Final\3.Proyecto"
#    powershell -ExecutionPolicy Bypass -File .\infraestructura\claves\cambiar-claves.ps1
#  Si algo falla a medio camino, se puede volver a correr: no rompe nada.
# =====================================================================
# Docker escribe su avance en la salida de errores: con 'Stop', PowerShell 5 lo tomaría como falla.
# Por eso cada paso revisa $LASTEXITCODE y corta él mismo si algo sale mal.
$ErrorActionPreference = 'Continue'
$raiz = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $raiz
$archivoEnv = Join-Path $raiz '.env'
if (-not (Test-Path $archivoEnv)) { throw "No encuentro el .env en $raiz" }

# ---------- Esta parte lee el .env actual (clave=valor) ----------
$lineas = [System.IO.File]::ReadAllLines($archivoEnv)
function Valor($nombre, $porDefecto) {
    foreach ($l in $lineas) { if ($l -match "^$nombre=(.*)$") { return $Matches[1].Trim() } }
    return $porDefecto
}
$pgUsuario    = Valor 'PG_USUARIO' 'emprendulce'
$mongoUsuario = Valor 'MONGO_USUARIO' 'emprendulce'

# ---------- En esta parte inventa las claves (generador seguro de Windows) ----------
function NuevaClave {
    $letras = [char[]]'ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789'
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    -join ($bytes | ForEach-Object { $letras[$_ % $letras.Length] })
}
$nuevas = [ordered]@{
    PG_CLAVE               = NuevaClave
    MONGO_CLAVE            = NuevaClave
    REDIS_CLAVE            = NuevaClave
    PG_CLAVE_USUARIOS      = NuevaClave
    PG_CLAVE_CATALOGO      = NuevaClave
    PG_CLAVE_PEDIDOS       = NuevaClave
    PG_CLAVE_ARCHIVOS      = NuevaClave
    PG_CLAVE_POSTULACIONES = NuevaClave
    PG_CLAVE_REPORTES      = NuevaClave
    PG_CLAVE_MIGA          = NuevaClave
    PG_CLAVE_PRODUCCION    = NuevaClave
}

# El docker-compose nuevo exige las claves por servicio. Mientras el .env no las tenga,
# se le pasan desde aquí (solo a este PowerShell, no quedan guardadas en ningún lado).
foreach ($n in @($nuevas.Keys | Where-Object { $_ -like 'PG_CLAVE_*' })) {
    Set-Item -Path "Env:$n" -Value $nuevas[$n]
}

# ---------- Esta parte revisa que las bases estén prendidas ----------
Write-Host '1. Revisando que PostgreSQL y MongoDB estén prendidos...'
docker compose up -d postgres mongo
for ($i = 0; $i -lt 30; $i++) {
    docker compose exec -T postgres pg_isready -U $pgUsuario -d emprendulce *> $null
    if ($LASTEXITCODE -eq 0) { break }
    Start-Sleep -Seconds 2
}
if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL no responde. Abre Docker Desktop y vuelve a intentar.' }

# ---------- 2 y 3. PostgreSQL: migración 11, usuarios por servicio y clave nueva de la dueña ----------
# Dentro del contenedor PostgreSQL deja entrar sin clave por el socket local, así que esto funciona
# aunque la clave del .env ya no calce.
Write-Host '2. PostgreSQL: pagos seguros, un usuario por microservicio y clave nueva...'
$sql = @"
\set ON_ERROR_STOP on
\i '/docker-entrypoint-initdb.d/11 pagos seguros.sql'
\set c_usuarios '$($nuevas.PG_CLAVE_USUARIOS)'
\set c_catalogo '$($nuevas.PG_CLAVE_CATALOGO)'
\set c_pedidos '$($nuevas.PG_CLAVE_PEDIDOS)'
\set c_archivos '$($nuevas.PG_CLAVE_ARCHIVOS)'
\set c_postulaciones '$($nuevas.PG_CLAVE_POSTULACIONES)'
\set c_reportes '$($nuevas.PG_CLAVE_REPORTES)'
\set c_miga '$($nuevas.PG_CLAVE_MIGA)'
\set c_produccion '$($nuevas.PG_CLAVE_PRODUCCION)'
\i /docker-entrypoint-initdb.d/roles/permisos.sql
\i '/docker-entrypoint-initdb.d/32 produccion del dia.sql'
ALTER ROLE "$pgUsuario" PASSWORD '$($nuevas.PG_CLAVE)';
"@
# Saltos de línea de Linux para psql
($sql -replace "`r`n", "`n") | docker compose exec -T postgres psql -q -U $pgUsuario -d emprendulce
if ($LASTEXITCODE -ne 0) { throw 'Falló el paso de PostgreSQL (no se cambió nada en el .env). Revisa el mensaje de arriba.' }

# ---------- 3. MongoDB: clave nueva ----------
# Se entra con el usuario y la clave que el contenedor de Mongo ya tiene en sus variables
# (MONGO_INITDB_ROOT_*), así no hay que escribir la clave antigua en ningún lado.
# El comando viaja por la entrada estándar del contenedor; la clave nueva son solo letras y números.
Write-Host '3. MongoDB: clave nueva...'
$sh = @'
mongosh --quiet -u "$MONGO_INITDB_ROOT_USERNAME" -p "$MONGO_INITDB_ROOT_PASSWORD" --authenticationDatabase admin admin --eval "db.changeUserPassword('$MONGO_INITDB_ROOT_USERNAME', 'CLAVE_NUEVA'); print('cambio-ok')"
'@
$sh = $sh.Replace('CLAVE_NUEVA', $nuevas.MONGO_CLAVE) -replace "`r`n", "`n"
$r = $sh | docker compose exec -T mongo sh 2>&1

# Si la clave que tiene el contenedor no sirve (la base se creó con otra, o un intento anterior
# alcanzó a cambiarla), se repara sin clave: se apaga Mongo, se abre su misma carpeta de datos con un
# contenedor temporal SIN puertos hacia afuera y sin pedir clave, se pone la clave nueva y se cierra.
# Los datos no se tocan.
if (($r -join "`n") -match 'Authentication failed') {
    Write-Host '   La clave guardada no sirve: reparando con un contenedor temporal (los datos no se tocan)...'
    if ($mongoUsuario -notmatch '^[A-Za-z0-9_.-]+$') { throw "MONGO_USUARIO tiene caracteres raros: $mongoUsuario" }
    docker compose stop mongo
    docker rm -f ed-mongo-reparar *> $null
    docker run -d --rm --name ed-mongo-reparar -v emprendulce_mongo_datos:/data/db mongo:8 mongod --noauth --bind_ip 127.0.0.1 | Out-Null
    if ($LASTEXITCODE -ne 0) { docker compose start mongo; throw 'No se pudo abrir el contenedor temporal de MongoDB.' }
    # Espera a que responda (hasta 1 minuto)
    $listo = $false
    for ($i = 0; $i -lt 30; $i++) {
        $p = docker exec ed-mongo-reparar mongosh --quiet --eval "db.adminCommand('ping').ok" 2>$null
        if (($p -join '') -match '1') { $listo = $true; break }
        Start-Sleep -Seconds 2
    }
    if ($listo) {
        $sh2 = "mongosh --quiet admin --eval `"db.changeUserPassword('$mongoUsuario', '$($nuevas.MONGO_CLAVE)'); print('cambio-ok')`"" -replace "`r`n", "`n"
        $r = $sh2 | docker exec -i ed-mongo-reparar sh 2>&1
    } else { $r = @('MongoDB temporal no respondió') }
    docker stop ed-mongo-reparar *> $null
    docker compose start mongo
}

if (($r -join "`n") -notmatch 'cambio-ok') {
    Write-Host 'Respuesta de MongoDB:'
    $r | ForEach-Object { Write-Host "   $_" }
    throw 'Falló el cambio en MongoDB (no se cambió nada en el .env). Pega el mensaje de arriba en el chat.'
}

# ---------- 4. Guardar el .env (sin MINIO) y dejarlo solo para tu usuario ----------
Write-Host '4. Guardando las claves en el .env...'
$salida = New-Object System.Collections.Generic.List[string]
$puestas = @{}
foreach ($l in $lineas) {
    if ($l -match '^MINIO_') { continue }                      # no se usaban
    $nombre = ($l -split '=', 2)[0]
    if ($nuevas.Contains($nombre)) {
        if (-not $puestas.ContainsKey($nombre)) { $salida.Add("$nombre=$($nuevas[$nombre])"); $puestas[$nombre] = $true }
        continue                                               # si estaba repetida, queda una sola
    }
    $salida.Add($l)
}
$faltan = @($nuevas.Keys | Where-Object { -not $puestas.ContainsKey($_) })
if ($faltan.Count -gt 0) {
    $salida.Add('')
    $salida.Add('# Un usuario de PostgreSQL por microservicio (cambiar-claves.ps1)')
    foreach ($n in $faltan) { $salida.Add("$n=$($nuevas[$n])") }
}
# UTF-8 sin BOM: Docker Compose no entiende el BOM
[System.IO.File]::WriteAllLines($archivoEnv, $salida, (New-Object System.Text.UTF8Encoding($false)))

# Solo tu usuario, el sistema y los administradores pueden abrir el .env
icacls $archivoEnv /inheritance:r /grant:r "$($env:USERDOMAIN)\$($env:USERNAME):(M)" "*S-1-5-18:(F)" "*S-1-5-32-544:(F)" | Out-Null

# Desde aquí las claves salen del .env: se quitan las que se habían pasado a mano
foreach ($n in @($nuevas.Keys | Where-Object { $_ -like 'PG_CLAVE_*' })) { Remove-Item -Path "Env:$n" -ErrorAction SilentlyContinue }

# ---------- 5. Reiniciar todo con las claves nuevas ----------
Write-Host '5. Reiniciando todo con las claves nuevas (tarda un poco)...'
docker compose up -d --build --force-recreate --remove-orphans
if ($LASTEXITCODE -ne 0) { throw 'No se pudo levantar todo. Las claves ya están en el .env; revisa el mensaje de arriba.' }
Start-Sleep -Seconds 20
docker compose ps

Write-Host ''
Write-Host 'Listo: cada base tiene su propia clave y cada microservicio entra con su propio usuario.'
Write-Host 'Las claves quedaron solo en el .env (no se mostraron en pantalla).'
