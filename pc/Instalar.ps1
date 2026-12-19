<#
.SYNOPSIS
  Permite ver este PC (CPU, RAM y red) desde La Fuerza en el celular.
.DESCRIPTION
  Sin opciones: instala Glances en su propia carpeta, lo deja arrancando con Windows y muestra el código para emparejar.
  -Emparejar    Código nuevo: otro celular, o cambió la dirección del PC. El código anterior deja de valer.
  -Desinstalar  Quita todo lo anterior.
  Solo pide permiso de administrador para la regla del firewall.
#>
[CmdletBinding(DefaultParameterSetName = 'Instalar')]
param(
    [Parameter(ParameterSetName = 'Emparejar', Mandatory = $true)][switch]$Emparejar,
    [Parameter(ParameterSetName = 'Desinstalar', Mandatory = $true)][switch]$Desinstalar,
    # Para pruebas: otra carpeta, y no tocar el firewall ni el arranque de Windows, ni mostrar el código.
    [string]$Carpeta = (Join-Path $env:LOCALAPPDATA 'LaFuerzaPC'),
    [switch]$SinSistema
)
Set-StrictMode -Version 2.0
$ErrorActionPreference = 'Stop'

$Puerto = 61208
$Regla = 'La Fuerza (ver este PC desde el celular)'
$Python = Join-Path $Carpeta 'entorno\Scripts\python.exe'
$PythonSinVentana = Join-Path $Carpeta 'entorno\Scripts\pythonw.exe'
$Preparador = Join-Path $Carpeta 'preparar.py'
$Configuracion = Join-Path $Carpeta 'glances.conf'
$Acceso = Join-Path ([Environment]::GetFolderPath('Startup')) 'La Fuerza PC.lnk'
$Servidor = Join-Path $Carpeta 'servir.py'
$Argumentos = '"{0}"' -f $Servidor

# Ejecuta un programa y se detiene si falla (PowerShell 5.1 no lo hace solo).
function Invoke-Programa {
    param([string]$Programa, [string[]]$Lista)
    & $Programa @Lista
    if ($LASTEXITCODE -ne 0) { throw "Falló: $Programa $($Lista -join ' ')" }
}

# Un Python de 64 bits de la 3.11 a la 3.14 (las que tienen paquetes con suma fijada).
function Find-Python {
    foreach ($version in '3.13', '3.14', '3.12', '3.11') {
        if (-not (Get-Command py -ErrorAction SilentlyContinue)) { break }
        $ruta = & py "-$version" -c 'import sys; print(sys.executable if sys.maxsize > 2**32 else \"\")' 2>$null
        if ($LASTEXITCODE -eq 0 -and $ruta) { return $ruta }
    }
    throw 'Falta Python 3.11 o superior de 64 bits. Instálalo desde https://www.python.org/downloads/ y vuelve a ejecutar esto.'
}

# Solo los procesos de ESTA instalación: los que tienen nuestro servir.py en su línea de comandos.
function Stop-Servidor {
    Get-CimInstance Win32_Process -Filter "Name='pythonw.exe' OR Name='python.exe'" |
        Where-Object { $_.CommandLine -and $_.CommandLine.Contains($Servidor) } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
}

function Start-Servidor {
    Stop-Servidor
    Start-Process -FilePath $PythonSinVentana -ArgumentList $Argumentos -WorkingDirectory $Carpeta
}

# Cambia el firewall con permiso de administrador. El puerto solo se abre para la red local (wifi, cable o USB).
function Set-Firewall {
    param([switch]$Quitar)
    $orden = "Get-NetFirewallRule -DisplayName '$Regla' -ErrorAction SilentlyContinue | Remove-NetFirewallRule"
    if (-not $Quitar) {
        $orden += "; New-NetFirewallRule -DisplayName '$Regla' -Direction Inbound -Action Allow -Protocol TCP " +
            "-LocalPort $Puerto -RemoteAddress LocalSubnet -Profile Any -ErrorAction Stop | Out-Null"
    }
    $codificada = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes("`$ErrorActionPreference='Stop'; $orden"))
    $powershell = Join-Path $env:SystemRoot 'System32\WindowsPowerShell\v1.0\powershell.exe'
    $proceso = Start-Process $powershell -Verb RunAs -Wait -PassThru -WindowStyle Hidden `
        -ArgumentList '-NoProfile', '-EncodedCommand', $codificada
    if ($proceso.ExitCode -ne 0) { throw 'No se pudo cambiar el firewall.' }
}

function New-AccesoDeInicio {
    $acceso = (New-Object -ComObject WScript.Shell).CreateShortcut($Acceso)
    $acceso.TargetPath = $PythonSinVentana
    $acceso.Arguments = $Argumentos
    $acceso.WorkingDirectory = $Carpeta
    $acceso.Description = 'La Fuerza: comparte CPU, RAM y red de este PC con tu celular'
    $acceso.Save()
}

function New-Emparejamiento {
    if (-not (Test-Path -LiteralPath $Python)) { throw 'Primero instala: ejecuta Instalar.ps1 sin opciones.' }
    Write-Host 'Escanea el código con La Fuerza. Cierra la ventana al terminar.' -ForegroundColor Cyan
    # El servidor toma la clave nueva al reiniciarse, y tiene que estar listo antes de que escanees: por eso el
    # preparador escribe la configuración, abre la ventana y aquí se reinicia mientras sigue abierta.
    $antes = if (Test-Path -LiteralPath $Configuracion) { (Get-Item -LiteralPath $Configuracion).LastWriteTimeUtc } else { [datetime]::MinValue }
    $ventana = Start-Process -FilePath $Python -ArgumentList ('"{0}" emparejar "{1}"' -f $Preparador, $Carpeta) -NoNewWindow -PassThru
    $null = $ventana.Handle   # Sin esto PowerShell 5.1 pierde el código de salida.
    while (-not $ventana.HasExited) {
        if ((Test-Path -LiteralPath $Configuracion) -and (Get-Item -LiteralPath $Configuracion).LastWriteTimeUtc -gt $antes) { break }
        Start-Sleep -Milliseconds 200
    }
    if ($ventana.HasExited -and $ventana.ExitCode -ne 0) { throw 'No se pudo crear el código.' }
    Start-Servidor
    $ventana.WaitForExit()
}

function Install-Todo {
    $base = Find-Python
    New-Item -ItemType Directory -Force -Path $Carpeta | Out-Null
    Stop-Servidor
    # Si se ejecuta la copia ya instalada (reparar), los archivos ya están en su sitio.
    if ($PSScriptRoot -ne $Carpeta) {
        foreach ($archivo in 'Instalar.ps1', 'preparar.py', 'servir.py', 'requisitos.txt') {
            Copy-Item -LiteralPath (Join-Path $PSScriptRoot $archivo) -Destination $Carpeta -Force
        }
    }
    Write-Host '1/3 Instalando Glances (unos 45 MB)...'
    if (-not (Test-Path -LiteralPath $Python)) { Invoke-Programa $base @('-m', 'venv', (Join-Path $Carpeta 'entorno')) }
    Invoke-Programa $Python @('-m', 'pip', 'install', '--quiet', '--disable-pip-version-check', '--no-deps', '--only-binary', ':all:',
        '--require-hashes', '-r', (Join-Path $Carpeta 'requisitos.txt'))
    Invoke-Programa $Python @($Preparador, 'certificado', $Carpeta)
    if ($SinSistema) { Write-Host 'Listo (sin firewall, arranque ni código).'; return }
    Write-Host '2/3 Abriendo el puerto solo para tu red local (Windows te pedirá permiso)...'
    Set-Firewall
    New-AccesoDeInicio
    Write-Host '3/3 Emparejando...'
    New-Emparejamiento
    Write-Host 'Listo. Este PC se podrá ver desde el celular cada vez que inicies sesión.' -ForegroundColor Green
}

function Uninstall-Todo {
    Stop-Servidor
    if (-not $SinSistema) {
        if (Test-Path -LiteralPath $Acceso) { Remove-Item -LiteralPath $Acceso }
        Set-Firewall -Quitar
    }
    # Solo se borra si de verdad es nuestra carpeta.
    if (Test-Path -LiteralPath $Preparador) {
        Start-Sleep -Seconds 1
        Remove-Item -LiteralPath $Carpeta -Recurse -Force
    }
    Write-Host 'La Fuerza se quitó de este PC. En el celular, toca «Quitar» en este PC.' -ForegroundColor Green
}

switch ($PSCmdlet.ParameterSetName) {
    'Emparejar' { New-Emparejamiento }
    'Desinstalar' { Uninstall-Todo }
    default { Install-Todo }
}
