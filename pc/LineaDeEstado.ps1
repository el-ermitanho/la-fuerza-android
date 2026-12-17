# LineaDeEstado.ps1 — lo que Claude Code ejecuta como "statusLine".
#
# Lee por stdin (UTF-8) el JSON de Claude Code, imprime UNA línea y sale con 0.
# Si toca publicar (reglas del contrato), deja los datos en %APPDATA%\LaFuerza\pendiente-*.json,
# lanza Publicar.ps1 oculto y desacoplado y, después, guarda estado.json (Claude Code puede cancelar
# este script en cualquier momento si llega otra actualización). Nunca falla: ante cualquier error
# imprime algo mínimo. Stdin de más de 1 MiB se descarta.

$ErrorActionPreference = 'Stop'

# Como máximo 1 MiB de stdin (el JSON real ocupa unos pocos KB). Si se pasa: $null y línea mínima.
function Read-EntradaEstandar {
    if (-not [Console]::IsInputRedirected) { return '' }
    $lector = New-Object IO.StreamReader([Console]::OpenStandardInput(), (New-Object Text.UTF8Encoding($false)))
    try { return (Read-TextoLimitado -Lector $lector -Maximo 1048576) } finally { $lector.Dispose() }
}

# Escribe bytes UTF-8 directamente (no depende de la página de códigos de la consola).
function Write-SalidaUtf8 {
    param([string]$Texto)
    $bytes = (New-Object Text.UTF8Encoding($false)).GetBytes($Texto + "`n")
    $salida = [Console]::OpenStandardOutput()
    $salida.Write($bytes, 0, $bytes.Length)
    $salida.Flush()
}

# Proceso nuevo, ventana oculta, sin heredar stdin/stdout (UseShellExecute), sin esperar.
# En Windows usa powershell.exe por ruta completa (System32), nunca el primero que aparezca en el PATH.
# Nota: -ExecutionPolicy Bypass solo afecta a este proceso; el riesgo es que cualquier programa con tu
# usuario puede editar los scripts de %LOCALAPPDATA%\LaFuerza (ver README, «Seguridad»).
function Start-PublicadorOculto {
    param([string]$Script, [string]$Datos)
    $esWindows = [Environment]::OSVersion.Platform -eq [PlatformID]::Win32NT
    $info = New-Object Diagnostics.ProcessStartInfo
    $info.FileName = Select-EjecutablePowerShell -EsWindows $esWindows -SystemRoot $env:SystemRoot `
        -Actual ([Diagnostics.Process]::GetCurrentProcess().MainModule.FileName)
    $ventana = ''
    # -WindowStyle solo existe en Windows (en otras plataformas pwsh lo rechaza).
    if ($esWindows) { $ventana = '-WindowStyle Hidden ' }
    $info.Arguments = '-NoProfile -NonInteractive -ExecutionPolicy Bypass {0}-File "{1}" -Datos "{2}"' -f $ventana, $Script, $Datos
    $info.UseShellExecute = $true
    $info.WindowStyle = [Diagnostics.ProcessWindowStyle]::Hidden
    $null = [Diagnostics.Process]::Start($info)
}

$linea = 'Claude'
$modelo = $null
$ajustes = $null
$rutas = $null
$ahora = 0
try {
    Import-Module (Join-Path $PSScriptRoot 'LaFuerza.psm1') -Force
    $entrada = Read-EntradaEstandar
    if ($null -ne $entrada) {
        $ahora = Get-AhoraUnix
        $rutas = Get-RutasLaFuerza
        $ajustes = Get-AjustesLaFuerza $rutas
        $modelo = ConvertFrom-EntradaClaude -Texto $entrada -Ahora $ahora
        $linea = Format-LineaEstado -Modelo $modelo -Ahora $ahora -Colores $ajustes.Colores
    }
}
catch { }

try { Write-SalidaUtf8 $linea } catch { }

if ($null -ne $modelo) {
    try {
        $lanzador = { param($Script, $Datos) Start-PublicadorOculto -Script $Script -Datos $Datos }
        Invoke-PublicacionSiToca -Modelo $modelo -Ahora $ahora -Ajustes $ajustes -Rutas $rutas `
            -ScriptPublicador (Join-Path $PSScriptRoot 'Publicar.ps1') -Lanzador $lanzador
    }
    catch { try { Write-Registro -Mensaje ('línea de estado: no se pudo lanzar la publicación: ' + $_.Exception.Message) -Rutas $rutas } catch { } }
}

exit 0
