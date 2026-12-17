# Instalar.ps1 — asistente de La Fuerza para PC (Windows PowerShell 5.1; si lo abres con PowerShell 7
# se relanza solo con powershell.exe 5.1, porque pwsh 7.0–7.4 convierte las fechas ISO de settings.json).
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

# PowerShell 7 (Core) reescribe settings.json peor (fechas ISO → otro formato). En Windows se relanza con
# Windows PowerShell 5.1; si no se puede, se avisa (la verificación de ida y vuelta impide escribir si algo cambiaría).
if ($PSVersionTable.PSEdition -eq 'Core') {
    $ps51 = Get-RutaWindowsPowerShell
    $esWindows = [Environment]::OSVersion.Platform -eq [PlatformID]::Win32NT
    if ($esWindows -and (Test-Path -LiteralPath $ps51 -PathType Leaf) -and -not $env:LAFUERZA_SIN_RELANZAR) {
        Write-Host 'Estás en PowerShell 7; continúo con Windows PowerShell 5.1 (recomendado para editar settings.json).' -ForegroundColor Yellow
        $argumentos = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $PSCommandPath)
        if ($Desinstalar) { $argumentos += '-Desinstalar' }
        $env:LAFUERZA_SIN_RELANZAR = '1'
        try { & $ps51 @argumentos }
        finally { Remove-Item -Path Env:LAFUERZA_SIN_RELANZAR -ErrorAction SilentlyContinue }
        exit $LASTEXITCODE
    }
    Write-Warning ('Estás en PowerShell 7. Se recomienda Windows PowerShell 5.1 (powershell.exe): si settings.json tiene ' +
        'fechas o números enormes, el instalador no lo tocará y tendrás que agregar la statusLine a mano.')
}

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

$script:AyudaNombres = @{
    Dueno = 'Valor no válido: solo letras, números y guiones (sin guion al principio ni al final), hasta 39.'
    Repo  = 'Valor no válido: letras, números, punto, guion y guion bajo (no "." ni ".."), hasta 100.'
    Rama  = 'Valor no válido: letras, números, punto, guion, guion bajo y "/" entre partes (sin "..").'
    Ruta  = 'Valor no válido: partes separadas por "/", sin "..", "\", "?", "#" ni "%", hasta 255.'
}

function Read-NombreValidado {
    param([string]$Pregunta, [string]$PorDefecto, [ValidateSet('Dueno', 'Repo', 'Rama', 'Ruta')][string]$Tipo)
    while ($true) {
        $valor = Read-Valor $Pregunta $PorDefecto
        $valido = $false
        if ($Tipo -eq 'Ruta') { $valido = Test-RutaArchivoRepo $valor }
        else { $valido = Test-NombreGitHub $valor -Tipo $Tipo }
        if ($valido) { return $valor }
        Write-Host ('  ' + $script:AyudaNombres[$Tipo]) -ForegroundColor Yellow
    }
}

# Todo lo que se imprime y viene de fuera (settings.json, errores) pasa por aquí: sin controles ni secretos.
function Format-TextoSeguro {
    param([AllowNull()][string]$Texto)
    return (Hide-Secretos (Remove-CaracteresControl $Texto))
}

function Write-Paso { param([string]$Texto) Write-Host ''; Write-Host "== $Texto" -ForegroundColor Cyan }

#endregion

#region settings.json de Claude Code

function Get-RutaConfiguracionClaude {
    $carpeta = $env:CLAUDE_CONFIG_DIR
    if (-not $carpeta) { $carpeta = Join-Path ([Environment]::GetFolderPath('UserProfile')) '.claude' }
    return (Join-Path $carpeta 'settings.json')
}

function Read-TextoConfiguracion {
    param([string]$Ruta)
    if (-not (Test-Path -LiteralPath $Ruta)) { return '' }
    return [IO.File]::ReadAllText($Ruta, [Text.Encoding]::UTF8)
}

function Get-RespaldosConfiguracion {
    param([string]$Ruta)
    $carpeta = Split-Path -Parent $Ruta
    $patron = (Split-Path -Leaf $Ruta) + '.respaldo-lafuerza-*'
    return @(Get-ChildItem -LiteralPath $carpeta -Filter $patron -File -ErrorAction SilentlyContinue)
}

# Copia de seguridad antes de escribir. Solo se guardan las 5 más recientes (pueden contener claves de "env").
function Backup-ConfiguracionClaude {
    param([string]$Ruta)
    if (-not (Test-Path -LiteralPath $Ruta)) { return $null }
    $copia = '{0}.respaldo-lafuerza-{1}' -f $Ruta, (Get-Date -Format 'yyyyMMdd-HHmmss-fff')
    Copy-Item -LiteralPath $Ruta -Destination $copia
    Write-Host "  Copia de seguridad: $copia"
    $respaldos = Get-RespaldosConfiguracion $Ruta
    foreach ($nombre in (Select-RespaldosSobrantes -Nombres @($respaldos | ForEach-Object { $_.Name }) -Conservar 5)) {
        Remove-Item -LiteralPath (Join-Path (Split-Path -Parent $Ruta) $nombre) -Force -ErrorAction SilentlyContinue
    }
    return $copia
}

# Escribe el texto ya verificado (New-TextoConfiguracion) y lo relee del disco: si lo leído no es el
# original con solo la statusLine cambiada, restaura la copia de seguridad (o borra el archivo nuevo).
function Save-ConfiguracionClaude {
    param([string]$Ruta, [string]$TextoOriginal, [string]$TextoNuevo, $Comando, [string]$Copia)
    Write-ArchivoTextoAtomico $Ruta $TextoNuevo
    $original = '{}'
    if (-not [string]::IsNullOrWhiteSpace($TextoOriginal)) { $original = $TextoOriginal }
    $releida = ConvertFrom-JsonSeguro (Read-TextoConfiguracion $Ruta)
    if (-not (Test-CambioSoloLineaEstado -Antes (ConvertFrom-JsonSeguro $original) -Despues $releida -Comando $Comando)) {
        if ($Copia) { Copy-Item -LiteralPath $Copia -Destination $Ruta -Force }
        elseif ([string]::IsNullOrEmpty($TextoOriginal)) { Remove-Item -LiteralPath $Ruta -Force -ErrorAction SilentlyContinue }
        throw 'settings.json no quedó como esperaba; lo dejé como estaba.'
    }
}

function Install-LineaEstado {
    param([string]$Comando)
    $ruta = Get-RutaConfiguracionClaude
    $original = Read-TextoConfiguracion $ruta
    # Verifica la ida y vuelta ANTES de tocar nada (lanza si settings.json no es JSON o si cambiaría otra cosa).
    $nuevo = New-TextoConfiguracion -TextoOriginal $original -Comando $Comando
    $estado = Get-EstadoLineaEstado (ConvertFrom-JsonSeguro $original)
    if ($estado -eq 'ajena') {
        Write-Host '  Ya tienes otra statusLine:' -ForegroundColor Yellow
        Write-Host ('    ' + (Format-TextoSeguro ([string](Get-Propiedad (ConvertFrom-JsonSeguro $original) @('statusLine', 'command')))))
        if (-not (Read-SiNo '  ¿Reemplazarla por la de La Fuerza?' $false)) {
            Write-Host '  No toqué settings.json. Puedes agregarla a mano:'
            Write-Host "    `"statusLine`": { `"type`": `"command`", `"command`": $(ConvertTo-Json $Comando) }"
            return
        }
    }
    $null = New-Item -ItemType Directory -Path (Split-Path -Parent $ruta) -Force
    $copia = Backup-ConfiguracionClaude $ruta
    Save-ConfiguracionClaude -Ruta $ruta -TextoOriginal $original -TextoNuevo $nuevo -Comando $Comando -Copia $copia
    Write-Host "  statusLine configurada en $ruta" -ForegroundColor Green
}

function Uninstall-LineaEstado {
    $ruta = Get-RutaConfiguracionClaude
    if (-not (Test-Path -LiteralPath $ruta)) { Write-Host '  No hay settings.json.'; return }
    $original = Read-TextoConfiguracion $ruta
    $estado = Get-EstadoLineaEstado (ConvertFrom-JsonSeguro $original)
    if ($estado -ne 'propia') { Write-Host "  La statusLine no es de La Fuerza ($estado); no la toco."; return }
    $nuevo = New-TextoConfiguracion -TextoOriginal $original -Comando $null
    $copia = Backup-ConfiguracionClaude $ruta
    Save-ConfiguracionClaude -Ruta $ruta -TextoOriginal $original -TextoNuevo $nuevo -Comando $null -Copia $copia
    Write-Host '  statusLine de La Fuerza quitada.' -ForegroundColor Green
}

#endregion

#region Token, ajustes y archivos

# Solo tokens fine-grained (github_pat_…): un clásico (ghp_…) da acceso a todos tus repos.
function Save-TokenCifrado {
    param([string]$Ruta)
    while ($true) {
        $seguro = Read-Host 'Token fine-grained de GitHub (no se muestra)' -AsSecureString
        $plano = ConvertFrom-SecureStringPlano $seguro
        $problema = Test-FormatoTokenPc -Token $plano.Trim()
        $plano = $null
        if ($null -eq $problema) { break }
        Write-Host ('  ' + $problema) -ForegroundColor Yellow
    }
    # DPAPI, alcance usuario actual: solo este usuario en este PC puede descifrarlo.
    $cifrado = ConvertFrom-SecureString -SecureString $seguro
    Write-ArchivoTextoAtomico $Ruta $cifrado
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

# M-1 y B-3: el repo debe ser privado, el token fine-grained (sin X-OAuth-Scopes) y con permiso de escritura.
function Test-ConexionRepo {
    param([string]$Dueno, [string]$Repo, [string]$Token)
    try {
        $consulta = Invoke-ConsultaRepo -Dueno $Dueno -Repo $Repo -Token $Token -AgenteUsuario 'LaFuerza-PC/0.2 (+instalador)'
    }
    catch {
        Write-Host ('  No pude leer el repo: ' + (Format-TextoSeguro $_.Exception.Message)) -ForegroundColor Red
        Write-Host '  Revisa dueño/repo y que el token tenga acceso a ese repo (Contents: Read and write).'
        return $false
    }
    $veredicto = Test-PermisosRepo -Repo $consulta.Repo -Cabeceras $consulta.Cabeceras
    foreach ($aviso in @($veredicto.Avisos)) { Write-Host ('  Aviso: ' + $aviso) -ForegroundColor Yellow }
    if (@($veredicto.Errores).Count -gt 0) {
        foreach ($error1 in @($veredicto.Errores)) { Write-Host ('  ' + $error1) -ForegroundColor Red }
        return $false
    }
    Write-Host '  Conexión correcta: repo privado, token fine-grained con permiso de escritura.' -ForegroundColor Green
    return $true
}

#endregion

#region Flujos principales

function Install-LaFuerza {
    $rutas = Get-RutasLaFuerza
    Write-Host 'La Fuerza para PC: publica tu % semanal de Claude (desde la línea de estado de Claude Code).'

    Write-Paso 'Repositorio PRIVADO de datos'
    $dueno = Read-NombreValidado 'Dueño (usuario u organización de GitHub)' '' -Tipo Dueno
    $repo = Read-NombreValidado 'Repo' 'la-fuerza-datos' -Tipo Repo
    $rama = Read-NombreValidado 'Rama' 'main' -Tipo Rama
    $ruta = Read-NombreValidado 'Ruta del archivo' 'uso.json' -Tipo Ruta

    Write-Paso 'Token (fine-grained, solo ese repo, Contents: Read and write)'
    $null = New-Item -ItemType Directory -Path $rutas.Datos -Force
    $pedirToken = $true
    if (Test-Path -LiteralPath $rutas.Token) { $pedirToken = Read-SiNo 'Ya hay un token guardado. ¿Reemplazarlo?' $false }
    if ($pedirToken) { Save-TokenCifrado $rutas.Token }
    Write-Host "  Token cifrado (DPAPI) en $($rutas.Token)"
    Save-Ajustes -Rutas $rutas -Dueno $dueno -Repo $repo -Rama $rama -Ruta $ruta

    Write-Paso 'Prueba de conexión'
    $token = Read-TokenCifrado $rutas.Token
    $seguir = Test-ConexionRepo -Dueno $dueno -Repo $repo -Token $token
    $token = $null
    if (-not $seguir) { Write-Host 'Instalación detenida. Corrige y vuelve a ejecutar.'; return }

    Write-Paso 'Archivos y Claude Code'
    Copy-Programa $rutas
    try { $comando = New-ComandoLineaEstado -RutaScript (Join-Path $rutas.Programa 'LineaDeEstado.ps1') }
    catch { Write-Host ('  ' + (Format-TextoSeguro $_.Exception.Message)) -ForegroundColor Red; return }
    Install-LineaEstado -Comando $comando

    Write-Paso 'Listo'
    Write-Host 'Abre Claude Code y envía un mensaje: la ventana semanal aparece tras la primera respuesta.'
    Write-Host "Registro de publicaciones: $($rutas.Registro)"
}

function Uninstall-LaFuerza {
    $rutas = Get-RutasLaFuerza
    Write-Paso 'Claude Code'
    Uninstall-LineaEstado
    $respaldos = Get-RespaldosConfiguracion (Get-RutaConfiguracionClaude)
    if ($respaldos.Count -gt 0 -and
        (Read-SiNo "¿Borrar las $($respaldos.Count) copias de seguridad de settings.json (pueden contener claves de `"env`")?" $false)) {
        $respaldos | Remove-Item -Force
        Write-Host '  Copias borradas.' -ForegroundColor Green
    }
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

try {
    if ($Desinstalar) { Uninstall-LaFuerza } else { Install-LaFuerza }
}
catch {
    Write-Host ('ERROR: ' + (Format-TextoSeguro $_.Exception.Message)) -ForegroundColor Red
    exit 1
}
