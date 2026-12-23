# =====================================================================
#  EMPRENDULCE: claves para cifrar los datos personales (archivo 27)
#
#  Qué hace:
#   1. Si el .env NO tiene CLAVE_DATOS o CLAVE_HUELLAS, inventa cada una (32 bytes al azar, en base64)
#      con el generador seguro de Windows y la agrega al final del .env.
#   2. Si ya las tiene, NO las toca: cambiarlas dejaría ilegibles los RUT, teléfonos y direcciones
#      que ya están cifrados.
#   Las claves nunca se muestran en pantalla.
#
#  IMPORTANTE: guarda una copia de esas dos líneas del .env en un lugar seguro (por ejemplo KeysApp).
#  Si se pierden, los datos cifrados no se pueden recuperar.
#
#  Uso (en PowerShell, en la carpeta del proyecto):
#    powershell -ExecutionPolicy Bypass -File .\infraestructura\claves\claves-cifrado.ps1
# =====================================================================
$ErrorActionPreference = 'Stop'
$raiz = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$archivoEnv = Join-Path $raiz '.env'
if (-not (Test-Path $archivoEnv)) { throw "No encuentro el .env en $raiz" }

# ---------- 1. Revisa cuáles faltan ----------
$texto = [System.IO.File]::ReadAllText($archivoEnv)
function Tiene($nombre) { return $texto -match "(?m)^$nombre=\S+" }

# ---------- 2. Inventa una clave de 32 bytes en base64 ----------
function NuevaClave {
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return [Convert]::ToBase64String($bytes)
}

# ---------- 3. Agrega solo las que faltan ----------
$agregadas = @()
$nuevas = ''
foreach ($n in @('CLAVE_DATOS', 'CLAVE_HUELLAS')) {
    if (-not (Tiene $n)) { $nuevas += "$n=$(NuevaClave)`r`n"; $agregadas += $n }
}
if ($agregadas.Count -eq 0) {
    Write-Host 'El .env ya tiene CLAVE_DATOS y CLAVE_HUELLAS. No se cambió nada.'
    exit 0
}
$encabezado = "`r`n# ---------- Cifrado de datos personales (archivo 27). NO cambiar: guarda una copia segura ----------`r`n"
if (-not $texto.EndsWith("`n")) { $encabezado = "`r`n" + $encabezado }
[System.IO.File]::AppendAllText($archivoEnv, $encabezado + $nuevas, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "Listo: se agregaron $($agregadas -join ' y ') al .env."
Write-Host 'Guarda una copia de esas líneas en un lugar seguro (por ejemplo KeysApp): sin ellas no se pueden leer los datos cifrados.'
