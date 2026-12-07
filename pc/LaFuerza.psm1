# LaFuerza.psm1 — lógica de La Fuerza para PC (línea de estado de Claude Code → uso.json).
#
# Compatible con Windows PowerShell 5.1 y PowerShell 7: sin '??', sin ternarios,
# sin ConvertFrom-Json -AsHashtable/-Depth. Guardado en UTF-8 con BOM.
#
# La mayor parte de las funciones son PURAS (no tocan disco ni red) y se prueban
# con Pester en pc/pruebas. Las de entrada/salida están al final, separadas.

Set-StrictMode -Off

$script:Invariante = [Globalization.CultureInfo]::InvariantCulture
$script:Esc = [string][char]27
$script:DiasSemana = @('dom', 'lun', 'mar', 'mié', 'jue', 'vie', 'sáb')
$script:PatronSecretos = '(github_pat_|gh[pousr]_|sk-ant-)[A-Za-z0-9_\-]+'
$script:PatronScriptPropio = 'LaFuerza[\\/]+LineaDeEstado\.ps1'

#region Utilidades de valores

# Navega propiedades de objetos de ConvertFrom-Json sin lanzar. Devuelve $null si falta algo.
function Get-Propiedad {
    param($Objeto, [string[]]$Camino)
    $actual = $Objeto
    foreach ($nombre in $Camino) {
        if ($null -eq $actual) { return $null }
        if (-not ($actual -is [System.Management.Automation.PSCustomObject])) { return $null }
        $propiedad = $actual.PSObject.Properties[$nombre]
        if ($null -eq $propiedad) { return $null }
        $actual = $propiedad.Value
    }
    return $actual
}

# Convierte a [double] solo si el valor es un número de verdad (no texto, no booleano, no objeto).
function ConvertTo-NumeroSeguro {
    param($Valor)
    if ($null -eq $Valor) { return $null }
    if ($Valor -is [bool] -or $Valor -is [string] -or $Valor -is [char] -or $Valor -is [datetime]) { return $null }
    if (-not ($Valor -is [ValueType])) { return $null }
    try { $numero = [double]$Valor } catch { return $null }
    if ([double]::IsNaN($numero) -or [double]::IsInfinity($numero)) { return $null }
    return $numero
}

# Porcentaje numérico acotado a 0..100, o $null si no es un número.
function ConvertTo-PorcentajeValido {
    param($Valor)
    $numero = ConvertTo-NumeroSeguro $Valor
    if ($null -eq $numero) { return $null }
    return [double][math]::Min(100.0, [math]::Max(0.0, $numero))
}

# Entero (truncado hacia abajo) o $null si no es un número.
function ConvertTo-EnteroSeguro {
    param($Valor)
    $numero = ConvertTo-NumeroSeguro $Valor
    if ($null -eq $numero) { return $null }
    return [long][math]::Floor($numero)
}

# Segundos Unix positivos o $null.
function ConvertTo-SegundosUnix {
    param($Valor)
    $entero = ConvertTo-EnteroSeguro $Valor
    if ($null -eq $entero -or $entero -le 0) { return $null }
    return $entero
}

# Quita caracteres de control (evita que el nombre del modelo inyecte secuencias ANSI).
function Remove-CaracteresControl {
    param([AllowNull()][string]$Texto)
    if ($null -eq $Texto) { return '' }
    return ($Texto -replace '[\x00-\x1F\x7F]', '')
}

#endregion

#region Entrada de Claude Code → modelo

function ConvertFrom-JsonSeguro {
    param([AllowNull()][AllowEmptyString()][string]$Texto)
    if ([string]::IsNullOrWhiteSpace($Texto)) { return $null }
    try { return ($Texto | ConvertFrom-Json -ErrorAction Stop) } catch { return $null }
}

# Una ventana (five_hour / seven_day) → @{ Porcentaje; Reinicia } o $null si falta, es inválida o ya venció.
function ConvertTo-Ventana {
    param($Nodo, [long]$Ahora)
    $porcentaje = ConvertTo-PorcentajeValido (Get-Propiedad $Nodo @('used_percentage'))
    $reinicia = ConvertTo-SegundosUnix (Get-Propiedad $Nodo @('resets_at'))
    if ($null -eq $porcentaje -or $null -eq $reinicia) { return $null }
    if ($reinicia -le $Ahora) { return $null }
    return [pscustomobject]@{ Porcentaje = $porcentaje; Reinicia = $reinicia }
}

function ConvertTo-TextoOpcional {
    param($Valor)
    if ($Valor -is [string] -and $Valor.Length -gt 0) { return $Valor }
    return $null
}

function Get-TextoOPorDefecto {
    param($Valor, [string]$PorDefecto)
    $texto = ConvertTo-TextoOpcional $Valor
    if ($null -eq $texto) { return $PorDefecto }
    return $texto
}

# Texto JSON que Claude Code pasa por stdin → modelo. Nunca lanza.
function ConvertFrom-EntradaClaude {
    param(
        [AllowNull()][AllowEmptyString()][string]$Texto,
        [long]$Ahora = (Get-AhoraUnix)
    )
    $raiz = ConvertFrom-JsonSeguro $Texto
    $valido = $raiz -is [System.Management.Automation.PSCustomObject]
    if (-not $valido) { $raiz = $null }
    $limites = Get-Propiedad $raiz @('rate_limits')
    return [pscustomobject]@{
        Valido     = $valido
        Modelo     = ConvertTo-TextoOpcional (Get-Propiedad $raiz @('model', 'display_name'))
        Directorio = ConvertTo-TextoOpcional (Get-Propiedad $raiz @('workspace', 'current_dir'))
        Contexto   = ConvertTo-PorcentajeValido (Get-Propiedad $raiz @('context_window', 'used_percentage'))
        Semana     = ConvertTo-Ventana (Get-Propiedad $limites @('seven_day')) $Ahora
        Sesion     = ConvertTo-Ventana (Get-Propiedad $limites @('five_hour')) $Ahora
    }
}

#endregion

#region Reglas de publicación

function Get-EnteroDeVentana {
    param($Ventana)
    if ($null -eq $Ventana) { return $null }
    return [long][math]::Floor($Ventana.Porcentaje)
}

function Get-ReiniciaDeVentana {
    param($Ventana)
    if ($null -eq $Ventana) { return $null }
    return [long]$Ventana.Reinicia
}

# Estado que se guarda tras lanzar una publicación (estado.json).
function New-EstadoPublicacion {
    param($Modelo, [long]$Ahora)
    return [pscustomobject][ordered]@{
        semana            = Get-EnteroDeVentana $Modelo.Semana
        sesion            = Get-EnteroDeVentana $Modelo.Sesion
        reiniciaSemana    = Get-ReiniciaDeVentana $Modelo.Semana
        reiniciaSesion    = Get-ReiniciaDeVentana $Modelo.Sesion
        ultimaPublicacion = $Ahora
    }
}

# Tras un fallo: conserva la huella pero adelanta el latido para reintentar en EsperaSegundos.
function New-EstadoReintento {
    param($Estado, [long]$Ahora, [long]$LatidoSegundos = 1800, [long]$EsperaSegundos = 300)
    return [pscustomobject][ordered]@{
        semana            = ConvertTo-EnteroSeguro (Get-Propiedad $Estado @('semana'))
        sesion            = ConvertTo-EnteroSeguro (Get-Propiedad $Estado @('sesion'))
        reiniciaSemana    = ConvertTo-EnteroSeguro (Get-Propiedad $Estado @('reiniciaSemana'))
        reiniciaSesion    = ConvertTo-EnteroSeguro (Get-Propiedad $Estado @('reiniciaSesion'))
        ultimaPublicacion = $Ahora - $LatidoSegundos + $EsperaSegundos
    }
}

function Test-ValoresIguales {
    param($A, $B)
    $a = ConvertTo-EnteroSeguro $A
    $b = ConvertTo-EnteroSeguro $B
    if ($null -eq $a -and $null -eq $b) { return $true }
    if ($null -eq $a -or $null -eq $b) { return $false }
    return ($a -eq $b)
}

# ¿Hay que publicar? Reglas del contrato: cambió un entero, cambió un reinicio, o latido.
# Si no hay ninguna ventana no se publica (no se pisa el último dato bueno del celular).
function Test-DebePublicar {
    param($Modelo, $Estado, [long]$Ahora, [long]$LatidoSegundos = 1800)
    if ($null -eq $Modelo.Semana -and $null -eq $Modelo.Sesion) { return $false }
    if ($null -eq $Estado) { return $true }
    $actual = New-EstadoPublicacion -Modelo $Modelo -Ahora $Ahora
    foreach ($campo in @('semana', 'sesion', 'reiniciaSemana', 'reiniciaSesion')) {
        if (-not (Test-ValoresIguales $actual.$campo (Get-Propiedad $Estado @($campo)))) { return $true }
    }
    $ultima = ConvertTo-EnteroSeguro (Get-Propiedad $Estado @('ultimaPublicacion'))
    if ($null -eq $ultima) { return $true }
    return (($Ahora - $ultima) -ge $LatidoSegundos)
}

#endregion

#region uso.json (contrato versión 1)

function Format-NumeroJson {
    param([double]$Numero)
    return ([math]::Round($Numero, 2)).ToString('0.##', $script:Invariante)
}

function ConvertTo-JsonVentana {
    param($Ventana)
    if ($null -eq $Ventana) { return 'null' }
    return '{"porcentaje":' + (Format-NumeroJson $Ventana.Porcentaje) +
           ',"reinicia":' + ([long]$Ventana.Reinicia).ToString($script:Invariante) + '}'
}

# Texto exacto de uso.json (compacto, cultura invariante, enteros en reinicia/actualizado).
function New-UsoJson {
    param($Modelo, [double]$Ahora)
    $actualizado = ([long][math]::Floor($Ahora)).ToString($script:Invariante)
    return '{"version":1,"semana":' + (ConvertTo-JsonVentana $Modelo.Semana) +
           ',"sesion":' + (ConvertTo-JsonVentana $Modelo.Sesion) +
           ',"actualizado":' + $actualizado + '}'
}

function New-MensajeCommit {
    param([string]$UsoJson)
    $porcentaje = ConvertTo-EnteroSeguro (Get-Propiedad (ConvertFrom-JsonSeguro $UsoJson) @('semana', 'porcentaje'))
    if ($null -eq $porcentaje) { return 'uso: semana sin dato' }
    return ('uso: semana {0} %' -f $porcentaje)
}

# ¿Es un uso.json publicable? (versión 1, objeto, máximo 4 KiB).
function Test-UsoJsonValido {
    param([AllowNull()][AllowEmptyString()][string]$Texto)
    if ([string]::IsNullOrEmpty($Texto)) { return $false }
    if ([Text.Encoding]::UTF8.GetByteCount($Texto) -gt 4096) { return $false }
    $objeto = ConvertFrom-JsonSeguro $Texto
    if (-not ($objeto -is [System.Management.Automation.PSCustomObject])) { return $false }
    if ((ConvertTo-EnteroSeguro (Get-Propiedad $objeto @('version'))) -ne 1) { return $false }
    return ($null -ne (ConvertTo-SegundosUnix (Get-Propiedad $objeto @('actualizado'))))
}

# De varios pendientes, el válido con 'actualizado' mayor (o $null si no hay ninguno válido).
function Select-UsoMasReciente {
    param([AllowNull()][string[]]$Textos)
    $mejor = $null
    $mejorFecha = [long]-1
    foreach ($texto in @($Textos)) {
        if (-not (Test-UsoJsonValido $texto)) { continue }
        $fecha = ConvertTo-SegundosUnix (Get-Propiedad (ConvertFrom-JsonSeguro $texto) @('actualizado'))
        if ($fecha -gt $mejorFecha) { $mejor = $texto; $mejorFecha = $fecha }
    }
    return $mejor
}

#endregion

#region Formato de la línea de estado

function Format-TiempoRestante {
    param([long]$Segundos)
    if ($Segundos -le 0) { return 'ahora' }
    if ($Segundos -lt 60) { return '<1 min' }
    $dias = [math]::Floor($Segundos / 86400)
    $horas = [math]::Floor(($Segundos % 86400) / 3600)
    $minutos = [math]::Floor(($Segundos % 3600) / 60)
    if ($dias -gt 0) { return (Join-Unidades $dias 'd' $horas 'h') }
    if ($horas -gt 0) { return (Join-Unidades $horas 'h' $minutos 'min') }
    return ('{0} min' -f $minutos)
}

function Join-Unidades {
    param($Mayor, [string]$UnidadMayor, $Menor, [string]$UnidadMenor)
    if ($Menor -gt 0) { return ('{0} {1} {2} {3}' -f $Mayor, $UnidadMayor, $Menor, $UnidadMenor) }
    return ('{0} {1}' -f $Mayor, $UnidadMayor)
}

function Format-HoraReinicio {
    param([long]$SegundosUnix, [TimeZoneInfo]$Zona = [TimeZoneInfo]::Local)
    $local = [TimeZoneInfo]::ConvertTime([DateTimeOffset]::FromUnixTimeSeconds($SegundosUnix), $Zona)
    return ('{0} {1}' -f $script:DiasSemana[[int]$local.DayOfWeek], $local.ToString('HH:mm', $script:Invariante))
}

function Get-ColorPorcentaje {
    param([double]$Porcentaje)
    if ($Porcentaje -lt 70) { return "$($script:Esc)[32m" }
    if ($Porcentaje -lt 90) { return "$($script:Esc)[33m" }
    return "$($script:Esc)[31m"
}

function Format-Porcentaje {
    param([double]$Porcentaje, [bool]$Colores)
    $texto = ('{0}%' -f [long][math]::Floor($Porcentaje))
    if (-not $Colores) { return $texto }
    return (Get-ColorPorcentaje $Porcentaje) + $texto + "$($script:Esc)[0m"
}

function Format-NombreModelo {
    param([AllowNull()][string]$Nombre)
    $limpio = (Remove-CaracteresControl $Nombre).Trim()
    if ($limpio.Length -eq 0) { return 'Claude' }
    if ($limpio.Length -gt 40) { return $limpio.Substring(0, 40) }
    return $limpio
}

# Una sola línea: «Opus · ctx 42% · Semana 41% (reinicia mié 21:00) · Sesión 23% (2 h 10 min)».
function Format-LineaEstado {
    param(
        $Modelo,
        [long]$Ahora = (Get-AhoraUnix),
        [TimeZoneInfo]$Zona = [TimeZoneInfo]::Local,
        [bool]$Colores = $true
    )
    $partes = New-Object System.Collections.Generic.List[string]
    $partes.Add((Format-NombreModelo $Modelo.Modelo))
    if ($null -ne $Modelo.Contexto) {
        $partes.Add('ctx ' + (Format-Porcentaje $Modelo.Contexto $Colores))
    }
    if ($null -ne $Modelo.Semana) {
        $partes.Add(('Semana {0} (reinicia {1})' -f (Format-Porcentaje $Modelo.Semana.Porcentaje $Colores),
                (Format-HoraReinicio $Modelo.Semana.Reinicia $Zona)))
    }
    if ($null -ne $Modelo.Sesion) {
        $partes.Add(('Sesión {0} ({1})' -f (Format-Porcentaje $Modelo.Sesion.Porcentaje $Colores),
                (Format-TiempoRestante ($Modelo.Sesion.Reinicia - $Ahora))))
    }
    if ($null -eq $Modelo.Semana -and $null -eq $Modelo.Sesion) { $partes.Add('uso: sin datos aún') }
    return ($partes -join ' · ')
}

#endregion

#region Secretos y nombres

function Hide-Secretos {
    param([AllowNull()][AllowEmptyString()][string]$Texto)
    if ($null -eq $Texto) { return '' }
    return ($Texto -replace $script:PatronSecretos, '$1****')
}

# Dueño, repo o rama de GitHub. Con -PermitirBarra acepta segmentos separados por '/'.
function Test-NombreGitHub {
    param([AllowNull()][AllowEmptyString()][string]$Valor, [switch]$PermitirBarra)
    if ([string]::IsNullOrEmpty($Valor) -or $Valor.Length -gt 200) { return $false }
    $segmentos = @($Valor)
    if ($PermitirBarra) { $segmentos = $Valor.Split('/') }
    foreach ($s in $segmentos) {
        if ($s -notmatch '^[A-Za-z0-9._-]+$' -or $s -eq '.' -or $s -eq '..') { return $false }
    }
    return $true
}

# Ruta de archivo dentro del repo: segmentos no vacíos, sin '.', '..', '\', '?', '#' ni controles.
function Test-RutaArchivoRepo {
    param([AllowNull()][AllowEmptyString()][string]$Ruta)
    if ([string]::IsNullOrEmpty($Ruta) -or $Ruta.Length -gt 300) { return $false }
    foreach ($s in $Ruta.Split('/')) {
        if ($s.Length -eq 0 -or $s -eq '.' -or $s -eq '..') { return $false }
        if ($s -match '[\x00-\x1F\x7F\\?#%]') { return $false }
    }
    return $true
}

function Join-RutaEscapada {
    param([string]$Ruta)
    return (($Ruta.Split('/') | ForEach-Object { [uri]::EscapeDataString($_) }) -join '/')
}

# URL de la API de contenidos; siempre https://api.github.com. Lanza si algún nombre es inválido.
function New-UrlContenidos {
    param([string]$Dueno, [string]$Repo, [string]$Ruta, [string]$Rama)
    if (-not (Test-NombreGitHub $Dueno)) { throw "Dueño inválido: '$Dueno'" }
    if (-not (Test-NombreGitHub $Repo)) { throw "Repo inválido: '$Repo'" }
    if (-not (Test-NombreGitHub $Rama -PermitirBarra)) { throw "Rama inválida: '$Rama'" }
    if (-not (Test-RutaArchivoRepo $Ruta)) { throw "Ruta inválida: '$Ruta'" }
    return ('https://api.github.com/repos/{0}/{1}/contents/{2}?ref={3}' -f $Dueno, $Repo,
        (Join-RutaEscapada $Ruta), [uri]::EscapeDataString($Rama))
}

function New-UrlRepo {
    param([string]$Dueno, [string]$Repo)
    if (-not (Test-NombreGitHub $Dueno)) { throw "Dueño inválido: '$Dueno'" }
    if (-not (Test-NombreGitHub $Repo)) { throw "Repo inválido: '$Repo'" }
    return ('https://api.github.com/repos/{0}/{1}' -f $Dueno, $Repo)
}

#endregion

#region settings.json de Claude Code

function New-ComandoLineaEstado {
    param([string]$RutaScript)
    return ('powershell -NoProfile -ExecutionPolicy Bypass -File "{0}"' -f $RutaScript)
}

# 'ausente' | 'propia' (apunta a nuestro LineaDeEstado.ps1) | 'ajena'.
function Get-EstadoLineaEstado {
    param($Configuracion)
    $linea = Get-Propiedad $Configuracion @('statusLine')
    if ($null -eq $linea) { return 'ausente' }
    $comando = Get-Propiedad $linea @('command')
    if ($comando -is [string] -and $comando -match $script:PatronScriptPropio) { return 'propia' }
    return 'ajena'
}

function Set-LineaEstadoEnConfiguracion {
    param($Configuracion, [string]$Comando)
    if (-not ($Configuracion -is [System.Management.Automation.PSCustomObject])) { $Configuracion = New-Object PSObject }
    $valor = [pscustomobject][ordered]@{ type = 'command'; command = $Comando; padding = 0 }
    if ($null -ne $Configuracion.PSObject.Properties['statusLine']) {
        $Configuracion.statusLine = $valor
    }
    else {
        $Configuracion | Add-Member -MemberType NoteProperty -Name 'statusLine' -Value $valor
    }
    return $Configuracion
}

function Remove-LineaEstadoDeConfiguracion {
    param($Configuracion)
    if ($null -ne $Configuracion -and $null -ne $Configuracion.PSObject.Properties['statusLine']) {
        $Configuracion.PSObject.Properties.Remove('statusLine')
    }
    return $Configuracion
}

# ConvertTo-Json con profundidad suficiente (por defecto es 2 y TRUNCA settings.json).
function ConvertTo-JsonConfiguracion {
    param($Configuracion)
    if ($PSVersionTable.PSVersion.Major -le 5) {
        # En 5.1, el ETS de System.Array serializa arreglos como {"value":[..],"Count":n}.
        Remove-TypeData -TypeName System.Array -ErrorAction SilentlyContinue
    }
    return ($Configuracion | ConvertTo-Json -Depth 64)
}

#endregion

#region Entrada/salida (no puras; no se prueban en Linux)

function Get-AhoraUnix {
    return [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
}

function Get-CarpetaEspecial {
    param([Environment+SpecialFolder]$Carpeta)
    return [Environment]::GetFolderPath($Carpeta, [Environment+SpecialFolderOption]::DoNotVerify)
}

# %APPDATA%\LaFuerza (datos: token cifrado, ajustes, estado, registro) y %LOCALAPPDATA%\LaFuerza (scripts).
function Get-RutasLaFuerza {
    $datos = Join-Path (Get-CarpetaEspecial 'ApplicationData') 'LaFuerza'
    $programa = Join-Path (Get-CarpetaEspecial 'LocalApplicationData') 'LaFuerza'
    return [pscustomobject]@{
        Datos    = $datos
        Programa = $programa
        Token    = Join-Path $datos 'token.dat'
        Ajustes  = Join-Path $datos 'ajustes.json'
        Estado   = Join-Path $datos 'estado.json'
        Registro = Join-Path $datos 'registro.txt'
    }
}

function Read-ArchivoJson {
    param([string]$Ruta)
    try {
        if (-not (Test-Path -LiteralPath $Ruta -PathType Leaf)) { return $null }
        return (ConvertFrom-JsonSeguro ([IO.File]::ReadAllText($Ruta, [Text.Encoding]::UTF8)))
    }
    catch { return $null }
}

# Escribe UTF-8 sin BOM a un temporal y lo mueve encima (no deja archivos a medias).
function Write-ArchivoTextoAtomico {
    param([string]$Ruta, [string]$Texto)
    $carpeta = Split-Path -Parent $Ruta
    if (-not (Test-Path -LiteralPath $carpeta)) { $null = New-Item -ItemType Directory -Path $carpeta -Force }
    $temporal = $Ruta + '.' + [guid]::NewGuid().ToString('N') + '.tmp'
    [IO.File]::WriteAllText($temporal, $Texto, (New-Object Text.UTF8Encoding($false)))
    try {
        if (Test-Path -LiteralPath $Ruta) { [IO.File]::Replace($temporal, $Ruta, [NullString]::Value) }
        else { [IO.File]::Move($temporal, $Ruta) }
    }
    finally {
        if (Test-Path -LiteralPath $temporal) { Remove-Item -LiteralPath $temporal -Force -ErrorAction SilentlyContinue }
    }
}

# Ajustes no secretos con valores por defecto.
function Get-AjustesLaFuerza {
    param($Rutas = (Get-RutasLaFuerza))
    $leido = Read-ArchivoJson $Rutas.Ajustes
    $colores = Get-Propiedad $leido @('colores')
    $latido = ConvertTo-EnteroSeguro (Get-Propiedad $leido @('latidoMinutos'))
    if (-not ($colores -is [bool])) { $colores = $true }
    if ($null -eq $latido -or $latido -lt 1) { $latido = 30 }
    return [pscustomobject]@{
        Dueno          = ConvertTo-TextoOpcional (Get-Propiedad $leido @('dueno'))
        Repo           = Get-TextoOPorDefecto (Get-Propiedad $leido @('repo')) 'la-fuerza-datos'
        Rama           = Get-TextoOPorDefecto (Get-Propiedad $leido @('rama')) 'main'
        Ruta           = Get-TextoOPorDefecto (Get-Propiedad $leido @('ruta')) 'uso.json'
        Colores        = [bool]$colores
        LatidoSegundos = [long]$latido * 60
    }
}

# Registro local enmascarado con rotación simple (registro.txt → registro.1.txt al pasar ~256 KB).
function Write-Registro {
    param([string]$Mensaje, $Rutas = (Get-RutasLaFuerza), [long]$MaximoBytes = 262144)
    try {
        if (-not (Test-Path -LiteralPath $Rutas.Datos)) { $null = New-Item -ItemType Directory -Path $Rutas.Datos -Force }
        $archivo = Get-Item -LiteralPath $Rutas.Registro -ErrorAction SilentlyContinue
        if ($null -ne $archivo -and $archivo.Length -gt $MaximoBytes) {
            Move-Item -LiteralPath $Rutas.Registro -Destination ($Rutas.Registro -replace '\.txt$', '.1.txt') -Force
        }
        $linea = '{0} [{1}] {2}' -f ([DateTime]::Now.ToString('yyyy-MM-dd HH:mm:ss', $script:Invariante)), $PID,
            (Hide-Secretos (Remove-CaracteresControl $Mensaje))
        [IO.File]::AppendAllText($Rutas.Registro, $linea + [Environment]::NewLine, (New-Object Text.UTF8Encoding($false)))
    }
    catch { }
}

#endregion

Export-ModuleMember -Function @(
    'ConvertFrom-EntradaClaude', 'Test-DebePublicar', 'New-EstadoPublicacion', 'New-EstadoReintento',
    'New-UsoJson', 'New-MensajeCommit', 'Test-UsoJsonValido', 'Select-UsoMasReciente', 'Format-TiempoRestante', 'Format-HoraReinicio', 'Format-LineaEstado',
    'Get-ColorPorcentaje', 'Hide-Secretos', 'Test-NombreGitHub', 'Test-RutaArchivoRepo', 'New-UrlContenidos', 'New-UrlRepo',
    'New-ComandoLineaEstado', 'Get-EstadoLineaEstado', 'Set-LineaEstadoEnConfiguracion',
    'Remove-LineaEstadoDeConfiguracion', 'ConvertTo-JsonConfiguracion', 'ConvertFrom-JsonSeguro',
    'ConvertTo-EnteroSeguro', 'Get-Propiedad', 'Remove-CaracteresControl',
    'Get-AhoraUnix', 'Get-RutasLaFuerza', 'Read-ArchivoJson', 'Write-ArchivoTextoAtomico',
    'Get-AjustesLaFuerza', 'Write-Registro'
)
