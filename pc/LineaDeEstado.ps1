# LineaDeEstado.ps1 — lo que Claude Code ejecuta como "statusLine".
#
# Lee por stdin (UTF-8) el JSON de Claude Code, imprime UNA línea y sale con 0.
# Si toca publicar (reglas del contrato), deja los datos en %APPDATA%\LaFuerza\pendiente-*.json
# y lanza Publicar.ps1 oculto y desacoplado. Nunca falla: ante cualquier error imprime algo mínimo.

$ErrorActionPreference = 'Stop'

function Read-EntradaEstandar {
    if (-not [Console]::IsInputRedirected) { return '' }
    $lector = New-Object IO.StreamReader([Console]::OpenStandardInput(), (New-Object Text.UTF8Encoding($false)))
    try { return $lector.ReadToEnd() } finally { $lector.Dispose() }
}

# Escribe bytes UTF-8 directamente (no depende de la página de códigos de la consola).
function Write-SalidaUtf8 {
    param([string]$Texto)
    $bytes = (New-Object Text.UTF8Encoding($false)).GetBytes($Texto + "`n")
    $salida = [Console]::OpenStandardOutput()
    $salida.Write($bytes, 0, $bytes.Length)
    $salida.Flush()
}

function Test-PublicacionConfigurada {
    param($Ajustes, $Rutas)
    if (-not $Ajustes.Dueno) { return $false }
    return (Test-Path -LiteralPath $Rutas.Token -PathType Leaf)
}

# Proceso nuevo, ventana oculta, sin heredar stdin/stdout (UseShellExecute), sin esperar.
function Start-PublicadorOculto {
    param([string]$Script, [string]$Datos)
    $info = New-Object Diagnostics.ProcessStartInfo
    $info.FileName = [Diagnostics.Process]::GetCurrentProcess().MainModule.FileName
    $ventana = ''
    # -WindowStyle solo existe en Windows (en otras plataformas pwsh lo rechaza).
    if ([Environment]::OSVersion.Platform -eq [PlatformID]::Win32NT) { $ventana = '-WindowStyle Hidden ' }
    $info.Arguments = '-NoProfile -NonInteractive -ExecutionPolicy Bypass {0}-File "{1}" -Datos "{2}"' -f $ventana, $Script, $Datos
    $info.UseShellExecute = $true
    $info.WindowStyle = [Diagnostics.ProcessWindowStyle]::Hidden
    $null = [Diagnostics.Process]::Start($info)
}

function Invoke-PublicacionSiToca {
    param($Modelo, [long]$Ahora, $Ajustes, $Rutas)
    if (-not (Test-PublicacionConfigurada $Ajustes $Rutas)) { return }
    $estado = Read-ArchivoJson $Rutas.Estado
    if (-not (Test-DebePublicar -Modelo $Modelo -Estado $estado -Ahora $Ahora -LatidoSegundos $Ajustes.LatidoSegundos)) { return }
    $pendiente = Join-Path $Rutas.Datos ('pendiente-{0}.json' -f [guid]::NewGuid().ToString('N'))
    Write-ArchivoTextoAtomico $pendiente (New-UsoJson -Modelo $Modelo -Ahora $Ahora)
    # El estado se guarda ANTES de lanzar, para que otra línea de estado simultánea no lance otro publicador.
    $nuevoEstado = New-EstadoPublicacion -Modelo $Modelo -Ahora $Ahora
    Write-ArchivoTextoAtomico $Rutas.Estado ($nuevoEstado | ConvertTo-Json -Compress)
    try {
        Start-PublicadorOculto -Script (Join-Path $PSScriptRoot 'Publicar.ps1') -Datos $pendiente
    }
    catch {
        $reintento = New-EstadoReintento -Estado $nuevoEstado -Ahora $Ahora -LatidoSegundos $Ajustes.LatidoSegundos
        Write-ArchivoTextoAtomico $Rutas.Estado ($reintento | ConvertTo-Json -Compress)
        throw
    }
}

$linea = 'Claude'
$modelo = $null
$ajustes = $null
$rutas = $null
$ahora = 0
try {
    Import-Module (Join-Path $PSScriptRoot 'LaFuerza.psm1') -Force
    $ahora = Get-AhoraUnix
    $rutas = Get-RutasLaFuerza
    $ajustes = Get-AjustesLaFuerza $rutas
    $modelo = ConvertFrom-EntradaClaude -Texto (Read-EntradaEstandar) -Ahora $ahora
    $linea = Format-LineaEstado -Modelo $modelo -Ahora $ahora -Colores $ajustes.Colores
}
catch { }

try { Write-SalidaUtf8 $linea } catch { }

if ($null -ne $modelo) {
    try { Invoke-PublicacionSiToca -Modelo $modelo -Ahora $ahora -Ajustes $ajustes -Rutas $rutas }
    catch { try { Write-Registro -Mensaje ('línea de estado: no se pudo lanzar la publicación: ' + $_.Exception.Message) -Rutas $rutas } catch { } }
}

exit 0
