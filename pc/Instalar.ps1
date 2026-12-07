# Instalar.ps1 — asistente de La Fuerza para PC (Windows PowerShell 5.1 o PowerShell 7).
#
#   powershell -NoProfile -ExecutionPolicy Bypass -File .\pc\Instalar.ps1
#   powershell -NoProfile -ExecutionPolicy Bypass -File .\pc\Instalar.ps1 -Desinstalar
#
# Instalar: pide repo de datos y token, guarda el token cifrado con DPAPI (solo tu usuario de
# Windows puede descifrarlo), copia los scripts a %LOCALAPPDATA%\LaFuerza, agrega "statusLine"
# a ~/.claude/settings.json (con copia de seguridad) y prueba la conexión con GitHub.
# Desinstalar: quita nuestra statusLine y, tras confirmar, borra las carpetas LaFuerza.

param([switch]$Desinstalar)

$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSScriptRoot 'LaFuerza.psm1') -Force

$script:ArchivosPrograma = @('LaFuerza.psm1', 'LineaDeEstado.ps1', 'Publicar.ps1', 'Instalar.ps1')

#region Diálogo

function Read-Valor {
    param([string]$Pregunta, [string]$PorDefecto = '')
    $sufijo = ''
    if ($PorDefecto) { $sufijo = " [$PorDefecto]" }
    $respuesta = (Read-Host ($Pregunta + $sufijo)).Trim()
    if ($respuesta.Length -eq 0) { return $PorDefecto }
    return $respuesta
}

function Read-SiNo {
    param([string]$Pregunta, [bool]$PorDefecto = $false)
    $opciones = '(s/N)'
    if ($PorDefecto) { $opciones = '(S/n)' }
    $respuesta = (Read-Host "$Pregunta $opciones").Trim().ToLowerInvariant()
    if ($respuesta.Length -eq 0) { return $PorDefecto }
    return ($respuesta -eq 's' -or $respuesta -eq 'si' -or $respuesta -eq 'sí')
}

function Read-NombreValidado {
    param([string]$Pregunta, [string]$PorDefecto, [switch]$PermitirBarra, [switch]$EsRuta)
    while ($true) {
        $valor = Read-Valor $Pregunta $PorDefecto
        $valido = $false
        if ($EsRuta) { $valido = Test-RutaArchivoRepo $valor }
        else { $valido = Test-NombreGitHub $valor -PermitirBarra:$PermitirBarra }
        if ($valido) { return $valor }
        Write-Host '  Valor no válido; usa letras, números, punto, guion y guion bajo.' -ForegroundColor Yellow
    }
}

function Write-Paso { param([string]$Texto) Write-Host ''; Write-Host "== $Texto" -ForegroundColor Cyan }

#endregion

#region settings.json de Claude Code

function Get-RutaConfiguracionClaude {
    $carpeta = $env:CLAUDE_CONFIG_DIR
    if (-not $carpeta) { $carpeta = Join-Path ([Environment]::GetFolderPath('UserProfile')) '.claude' }
    return (Join-Path $carpeta 'settings.json')
}

function Read-ConfiguracionClaude {
    param([string]$Ruta)
    if (-not (Test-Path -LiteralPath $Ruta)) { return (New-Object PSObject) }
    $texto = [IO.File]::ReadAllText($Ruta, [Text.Encoding]::UTF8)
    if ([string]::IsNullOrWhiteSpace($texto)) { return (New-Object PSObject) }
    $objeto = ConvertFrom-JsonSeguro $texto
    if (-not ($objeto -is [System.Management.Automation.PSCustomObject])) {
        throw "No pude leer $Ruta como JSON. No lo toco: corrígelo a mano y vuelve a ejecutar."
    }
    return $objeto
}

function Backup-ConfiguracionClaude {
    param([string]$Ruta)
    if (-not (Test-Path -LiteralPath $Ruta)) { return $null }
    $copia = '{0}.respaldo-lafuerza-{1}' -f $Ruta, (Get-Date -Format 'yyyyMMdd-HHmmss-fff')
    Copy-Item -LiteralPath $Ruta -Destination $copia
    Write-Host "  Copia de seguridad: $copia"
    return $copia
}

# Guarda y relee para comprobar que el comando quedó idéntico (escapes de '\' incluidos).
function Save-ConfiguracionClaude {
    param([string]$Ruta, $Configuracion, [string]$ComandoEsperado, [string]$Copia)
    Write-ArchivoTextoAtomico $Ruta (ConvertTo-JsonConfiguracion -Configuracion $Configuracion)
    $releida = Read-ConfiguracionClaude $Ruta
    $comando = Get-Propiedad $releida @('statusLine', 'command')
    if ($comando -ne $ComandoEsperado) {
        if ($Copia) { Copy-Item -LiteralPath $Copia -Destination $Ruta -Force }
        throw 'settings.json no quedó como esperaba; restauré la copia de seguridad.'
    }
}

function Install-LineaEstado {
    param([string]$Comando)
    $ruta = Get-RutaConfiguracionClaude
    $configuracion = Read-ConfiguracionClaude $ruta
    $estado = Get-EstadoLineaEstado $configuracion
    if ($estado -eq 'ajena') {
        Write-Host '  Ya tienes otra statusLine:' -ForegroundColor Yellow
        Write-Host ('    ' + (Get-Propiedad $configuracion @('statusLine', 'command')))
        if (-not (Read-SiNo '  ¿Reemplazarla por la de La Fuerza?' $false)) {
            Write-Host '  No toqué settings.json. Puedes agregarla a mano:'
            Write-Host "    `"statusLine`": { `"type`": `"command`", `"command`": $(ConvertTo-Json $Comando) }"
            return
        }
    }
    $null = New-Item -ItemType Directory -Path (Split-Path -Parent $ruta) -Force
    $copia = Backup-ConfiguracionClaude $ruta
    $configuracion = Set-LineaEstadoEnConfiguracion -Configuracion $configuracion -Comando $Comando
    Save-ConfiguracionClaude -Ruta $ruta -Configuracion $configuracion -ComandoEsperado $Comando -Copia $copia
    Write-Host "  statusLine configurada en $ruta" -ForegroundColor Green
}

function Uninstall-LineaEstado {
    $ruta = Get-RutaConfiguracionClaude
    if (-not (Test-Path -LiteralPath $ruta)) { Write-Host '  No hay settings.json.'; return }
    $configuracion = Read-ConfiguracionClaude $ruta
    $estado = Get-EstadoLineaEstado $configuracion
    if ($estado -ne 'propia') { Write-Host "  La statusLine no es de La Fuerza ($estado); no la toco."; return }
    $null = Backup-ConfiguracionClaude $ruta
    $configuracion = Remove-LineaEstadoDeConfiguracion -Configuracion $configuracion
    Write-ArchivoTextoAtomico $ruta (ConvertTo-JsonConfiguracion -Configuracion $configuracion)
    Write-Host '  statusLine de La Fuerza quitada.' -ForegroundColor Green
}

#endregion

#region Token, ajustes y archivos

function Save-TokenCifrado {
    param([string]$Ruta)
    while ($true) {
        $seguro = Read-Host 'Token fine-grained de GitHub (no se muestra)' -AsSecureString
        if ($seguro.Length -ge 20) { break }
        Write-Host '  Ese token parece demasiado corto.' -ForegroundColor Yellow
    }
    # DPAPI, alcance usuario actual: solo este usuario en este PC puede descifrarlo.
    $cifrado = ConvertFrom-SecureString -SecureString $seguro
    Write-ArchivoTextoAtomico $Ruta $cifrado
}

function Read-TokenPlano {
    param([string]$Ruta)
    $seguro = ConvertTo-SecureString -String ([IO.File]::ReadAllText($Ruta)).Trim()
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($seguro)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero) }
}

function Save-Ajustes {
    param($Rutas, [string]$Dueno, [string]$Repo, [string]$Rama, [string]$Ruta)
    $previos = Get-AjustesLaFuerza $Rutas
    $ajustes = [pscustomobject][ordered]@{
        dueno         = $Dueno
        repo          = $Repo
        rama          = $Rama
        ruta          = $Ruta
        colores       = $previos.Colores
        latidoMinutos = [int]($previos.LatidoSegundos / 60)
    }
    Write-ArchivoTextoAtomico $Rutas.Ajustes ($ajustes | ConvertTo-Json)
}

function Copy-Programa {
    param($Rutas)
    $null = New-Item -ItemType Directory -Path $Rutas.Programa -Force
    $origen = [IO.Path]::GetFullPath($PSScriptRoot).TrimEnd('\', '/')
    $destino = [IO.Path]::GetFullPath($Rutas.Programa).TrimEnd('\', '/')
    if ($origen -eq $destino) { Write-Host '  Ya se ejecuta desde la carpeta instalada; no copio.'; return }
    foreach ($nombre in $script:ArchivosPrograma) {
        Copy-Item -LiteralPath (Join-Path $PSScriptRoot $nombre) -Destination (Join-Path $Rutas.Programa $nombre) -Force
    }
    Write-Host "  Scripts copiados a $($Rutas.Programa)"
}

#endregion

#region Prueba de conexión

function Test-ConexionRepo {
    param([string]$Dueno, [string]$Repo, [string]$Token)
    if ($PSVersionTable.PSVersion.Major -le 5) {
        [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    }
    try {
        $repo = Invoke-RestMethod -Method Get -Uri (New-UrlRepo -Dueno $Dueno -Repo $Repo) -TimeoutSec 10 -UseBasicParsing `
            -UserAgent 'LaFuerza-PC/0.2 (+instalador)' -MaximumRedirection 0 `
            -Headers @{ Authorization = 'Bearer ' + $Token; Accept = 'application/vnd.github+json'; 'X-GitHub-Api-Version' = '2022-11-28' }
    }
    catch {
        Write-Host ('  No pude leer el repo: ' + (Hide-Secretos $_.Exception.Message)) -ForegroundColor Red
        Write-Host '  Revisa dueño/repo y que el token tenga acceso a ese repo (Contents: Read and write).'
        return $false
    }
    if (-not $repo.private) {
        Write-Host '  ¡ATENCIÓN! El repo es PÚBLICO. Debe ser PRIVADO: cualquiera vería tu uso.' -ForegroundColor Red
        return (Read-SiNo '  ¿Continuar igualmente?' $false)
    }
    Write-Host '  Conexión correcta; el repo es privado.' -ForegroundColor Green
    return $true
}

#endregion

#region Flujos principales

function Install-LaFuerza {
    $rutas = Get-RutasLaFuerza
    Write-Host 'La Fuerza para PC: publica tu % semanal de Claude (desde la línea de estado de Claude Code).'

    Write-Paso 'Repositorio PRIVADO de datos'
    $dueno = Read-NombreValidado 'Dueño (usuario u organización de GitHub)' ''
    $repo = Read-NombreValidado 'Repo' 'la-fuerza-datos'
    $rama = Read-NombreValidado 'Rama' 'main' -PermitirBarra
    $ruta = Read-NombreValidado 'Ruta del archivo' 'uso.json' -EsRuta

    Write-Paso 'Token (fine-grained, solo ese repo, Contents: Read and write)'
    $null = New-Item -ItemType Directory -Path $rutas.Datos -Force
    $pedirToken = $true
    if (Test-Path -LiteralPath $rutas.Token) { $pedirToken = Read-SiNo 'Ya hay un token guardado. ¿Reemplazarlo?' $false }
    if ($pedirToken) { Save-TokenCifrado $rutas.Token }
    Write-Host "  Token cifrado (DPAPI) en $($rutas.Token)"
    Save-Ajustes -Rutas $rutas -Dueno $dueno -Repo $repo -Rama $rama -Ruta $ruta

    Write-Paso 'Prueba de conexión'
    $token = Read-TokenPlano $rutas.Token
    $seguir = Test-ConexionRepo -Dueno $dueno -Repo $repo -Token $token
    $token = $null
    if (-not $seguir) { Write-Host 'Instalación detenida. Corrige y vuelve a ejecutar.'; return }

    Write-Paso 'Archivos y Claude Code'
    Copy-Programa $rutas
    Install-LineaEstado -Comando (New-ComandoLineaEstado -RutaScript (Join-Path $rutas.Programa 'LineaDeEstado.ps1'))

    Write-Paso 'Listo'
    Write-Host 'Abre Claude Code y envía un mensaje: la ventana semanal aparece tras la primera respuesta.'
    Write-Host "Registro de publicaciones: $($rutas.Registro)"
}

function Uninstall-LaFuerza {
    $rutas = Get-RutasLaFuerza
    Write-Paso 'Claude Code'
    Uninstall-LineaEstado
    Write-Paso 'Archivos'
    if (Read-SiNo "¿Borrar $($rutas.Datos) (token cifrado, ajustes, registro) y $($rutas.Programa)?" $false) {
        foreach ($carpeta in @($rutas.Datos, $rutas.Programa)) {
            if (Test-Path -LiteralPath $carpeta) { Remove-Item -LiteralPath $carpeta -Recurse -Force }
        }
        Write-Host '  Carpetas borradas.' -ForegroundColor Green
    }
    Write-Host 'Recuerda revocar el token en GitHub (Settings > Developer settings > Fine-grained tokens).'
}

#endregion

if ($Desinstalar) { Uninstall-LaFuerza } else { Install-LaFuerza }
