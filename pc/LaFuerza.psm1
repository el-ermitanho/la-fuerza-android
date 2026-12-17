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
# Reconoce la forma nueva (C:/…/LaFuerza/LineaDeEstado.ps1) y la vieja (C:\…\LaFuerza\LineaDeEstado.ps1).
$script:PatronScriptPropio = 'LaFuerza[\\/]+LineaDeEstado\.ps1'
# Mismo tope que app/.../datos/LectorDeUso.kt (MAX_SEGUNDOS): 9999-12-31T23:59:59Z.
$script:MaxSegundosUnix = [long]253402300799
# En PowerShell 7.5+ ConvertFrom-Json puede dejar las fechas ISO como texto (en 7.0–7.4 las convierte en DateTime).
$script:ParametrosJson = @{ ErrorAction = 'Stop' }
if ((Get-Command ConvertFrom-Json).Parameters.ContainsKey('DateKind')) { $script:ParametrosJson.DateKind = 'String' }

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
# Texto y objetos no son ValueType; una fecha sí, pero [double] de una fecha lanza y cae al catch.
function ConvertTo-NumeroSeguro {
    param($Valor)
    if ($Valor -is [bool] -or $Valor -is [char] -or -not ($Valor -is [ValueType])) { return $null }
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

# Entero (truncado hacia abajo) o $null si no es un número o no cabe en Int64.
function ConvertTo-EnteroSeguro {
    param($Valor)
    $numero = ConvertTo-NumeroSeguro $Valor
    if ($null -eq $numero) { return $null }
    try { return [long][math]::Floor($numero) } catch { return $null }
}

# Segundos Unix entre 0 y el tope del celular (LectorDeUso.MAX_SEGUNDOS), o $null.
function ConvertTo-SegundosUnix {
    param($Valor)
    $numero = ConvertTo-NumeroSeguro $Valor
    if ($null -eq $numero) { return $null }
    $piso = [math]::Floor($numero)
    if ($piso -lt 0 -or $piso -gt $script:MaxSegundosUnix) { return $null }
    return [long]$piso
}

# Quita controles C0/C1, DEL, formato (bidi, ancho cero) y separadores de línea/párrafo:
# nada de lo que se imprime puede inyectar secuencias de terminal ni invertir el texto.
function Remove-CaracteresControl {
    param([AllowNull()][string]$Texto)
    if ($null -eq $Texto) { return '' }
    return ($Texto -replace '[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]', '')
}

#endregion

#region Entrada de Claude Code → modelo

function ConvertFrom-JsonSeguro {
    param([AllowNull()][AllowEmptyString()][string]$Texto)
    if ([string]::IsNullOrWhiteSpace($Texto)) { return $null }
    $parametros = $script:ParametrosJson
    try { return ($Texto | ConvertFrom-Json @parametros) } catch { return $null }
}

# Una ventana (five_hour / seven_day) → @{ Porcentaje; Reinicia } o $null si falta, es inválida o ya venció.
function ConvertTo-Ventana {
    param($Nodo, [long]$Ahora)
    $porcentaje = ConvertTo-PorcentajeValido (Get-Propiedad $Nodo @('used_percentage'))
    $reinicia = ConvertTo-SegundosUnix (Get-Propiedad $Nodo @('resets_at'))
    if ($null -eq $porcentaje -or $null -eq $reinicia) { return $null }
    if ($reinicia -le $Ahora) { return $null }  # ya venció (o vence justo ahora)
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

function Get-PorcentajeDeVentana {
    param($Ventana)
    if ($null -eq $Ventana) { return $null }
    return (Get-PorcentajeTruncado $Ventana.Porcentaje)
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
        porcentajeSemana  = Get-PorcentajeDeVentana $Modelo.Semana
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
        porcentajeSemana  = ConvertTo-PorcentajeValido (Get-Propiedad $Estado @('porcentajeSemana'))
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

# Si Claude Code deja de mandar la semana (pasa en el reinicio semanal) y estado.json conoce la última,
# devuelve una copia del modelo con esa semana (su porcentaje y su 'reinicia', ya pasado): así el PC no
# publica "semana":null ni borra la semana del celular, que la muestra como «reiniciada, 0 %».
function Resolve-SemanaConocida {
    param($Modelo, $Estado)
    if ($null -ne $Modelo.Semana) { return $Modelo }
    $reinicia = ConvertTo-SegundosUnix (Get-Propiedad $Estado @('reiniciaSemana'))
    $porcentaje = ConvertTo-PorcentajeValido (Get-Propiedad $Estado @('porcentajeSemana'))
    if ($null -eq $porcentaje) { $porcentaje = ConvertTo-PorcentajeValido (Get-Propiedad $Estado @('semana')) }
    if ($null -eq $reinicia -or $null -eq $porcentaje) { return $Modelo }
    $copia = $Modelo.PSObject.Copy()
    $copia.Semana = [pscustomobject]@{ Porcentaje = $porcentaje; Reinicia = $reinicia }
    return $copia
}

# ¿Hay que publicar? Reglas del contrato: cambió un entero, cambió un reinicio, o latido.
# Si no hay ninguna ventana no se publica (no se pisa el último dato bueno del celular).
# Una semana ausente con la última conocida en el estado no cuenta como cambio.
# (Sin estado, o con un estado sin 'ultimaPublicacion', alguna comparación o el latido dan verdadero.)
function Test-DebePublicar {
    param($Modelo, $Estado, [long]$Ahora, [long]$LatidoSegundos = 1800)
    if ($null -eq $Modelo.Semana -and $null -eq $Modelo.Sesion) { return $false }
    $actual = New-EstadoPublicacion -Modelo (Resolve-SemanaConocida -Modelo $Modelo -Estado $Estado) -Ahora $Ahora
    foreach ($campo in @('semana', 'sesion', 'reiniciaSemana', 'reiniciaSesion')) {
        if (-not (Test-ValoresIguales $actual.$campo (Get-Propiedad $Estado @($campo)))) { return $true }
    }
    $ultima = ConvertTo-EnteroSeguro (Get-Propiedad $Estado @('ultimaPublicacion'))
    return (($Ahora - $ultima) -ge $LatidoSegundos)
}

#endregion

#region uso.json (contrato versión 1)

# Trunca (no redondea) a 2 decimales, como la app: 99.999 → 99.99 (nunca «100» antes de tiempo).
# Con [decimal] para que 0.29 no se convierta en 0.28 por el error binario de 0.29 * 100.
function Get-DecimalTruncado {
    param([double]$Numero)
    return ([math]::Floor([decimal]$Numero * 100) / 100)
}

function Get-PorcentajeTruncado {
    param([double]$Numero)
    return [double](Get-DecimalTruncado $Numero)
}

function Format-NumeroJson {
    param([double]$Numero)
    return (Get-DecimalTruncado $Numero).ToString('0.##', $script:Invariante)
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
    # Se corta por elementos de texto (no por unidades UTF-16) para no partir un emoji.
    $info = New-Object Globalization.StringInfo($limpio)
    if ($info.LengthInTextElements -gt 40) { return $info.SubstringByTextElements(0, 40) }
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

# Dueño, repo o rama de GitHub; mismas reglas que app/.../almacen/ValidadorDeOrigen.kt.
#   Dueño: 1–39 alfanuméricos y guiones, sin guion al principio ni al final (GitHub no admite '.' ni '_').
#   Repo:  1–100 de [A-Za-z0-9._-], sin ser '.' ni '..'.
#   Rama:  1–255 de [A-Za-z0-9._/-], sin '..', sin segmentos vacíos ni '.', sin '-' inicial ni '.lock' final.
# Siempre \A…\z y -cmatch: '$' aceptaría un salto de línea final y la búsqueda sin mayúsculas, el signo Kelvin.
function Test-NombreGitHub {
    param([AllowNull()][AllowEmptyString()][string]$Valor, [ValidateSet('Dueno', 'Repo', 'Rama')][string]$Tipo = 'Repo')
    switch ($Tipo) {
        'Dueno' { return ($Valor -cmatch '\A[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?\z') }
        'Repo' { return ($Valor -cmatch '\A[A-Za-z0-9._-]{1,100}\z' -and $Valor -ne '.' -and $Valor -ne '..') }
        default { return (Test-NombreRama $Valor) }
    }
}

function Test-NombreRama {
    param([string]$Valor)
    if ($Valor -cnotmatch '\A[A-Za-z0-9._/-]{1,255}\z') { return $false }
    if ($Valor.StartsWith('-') -or $Valor.EndsWith('.lock', [StringComparison]::Ordinal) -or $Valor.Contains('..')) { return $false }
    foreach ($s in $Valor.Split('/')) {
        if ($s.Length -eq 0 -or $s -eq '.') { return $false }
    }
    return $true
}

# Ruta de archivo dentro del repo: hasta 255 caracteres (como la app), segmentos no vacíos,
# sin '.', '..', '\', '?', '#', '%' ni controles.
function Test-RutaArchivoRepo {
    param([AllowNull()][AllowEmptyString()][string]$Ruta)
    if ([string]::IsNullOrEmpty($Ruta) -or $Ruta.Length -gt 255) { return $false }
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
    Assert-DuenoYRepo $Dueno $Repo
    if (-not (Test-NombreGitHub $Rama -Tipo Rama)) { throw "Rama inválida: '$(Remove-CaracteresControl $Rama)'" }
    if (-not (Test-RutaArchivoRepo $Ruta)) { throw "Ruta inválida: '$(Remove-CaracteresControl $Ruta)'" }
    return ('https://api.github.com/repos/{0}/{1}/contents/{2}?ref={3}' -f $Dueno, $Repo,
        (Join-RutaEscapada $Ruta), [uri]::EscapeDataString($Rama))
}

function Assert-DuenoYRepo {
    param([string]$Dueno, [string]$Repo)
    if (-not (Test-NombreGitHub $Dueno -Tipo Dueno)) { throw "Dueño inválido: '$(Remove-CaracteresControl $Dueno)'" }
    if (-not (Test-NombreGitHub $Repo -Tipo Repo)) { throw "Repo inválido: '$(Remove-CaracteresControl $Repo)'" }
}

function New-UrlRepo {
    param([string]$Dueno, [string]$Repo)
    Assert-DuenoYRepo $Dueno $Repo
    return ('https://api.github.com/repos/{0}/{1}' -f $Dueno, $Repo)
}

#endregion

#region settings.json de Claude Code

# powershell.exe de Windows PowerShell 5.1 por ruta completa (no por PATH).
function Get-RutaWindowsPowerShell {
    param([AllowNull()][AllowEmptyString()][string]$SystemRoot = $env:SystemRoot)
    if ([string]::IsNullOrEmpty($SystemRoot)) { $SystemRoot = 'C:\Windows' }
    return ($SystemRoot.TrimEnd('\', '/') + '\System32\WindowsPowerShell\v1.0\powershell.exe')
}

# Para el publicador: en Windows, powershell.exe de System32 si existe; si no, el ejecutable actual.
function Select-EjecutablePowerShell {
    param([bool]$EsWindows, [string]$SystemRoot, [string]$Actual)
    if ($EsWindows) {
        $ruta = Get-RutaWindowsPowerShell -SystemRoot $SystemRoot
        if (Test-Path -LiteralPath $ruta -PathType Leaf) { return $ruta }
    }
    return $Actual
}

# Ruta para el comando de statusLine: con '/' (lo que recomienda la documentación de Claude Code) y
# sin nada que bash o cmd puedan expandir dentro de comillas dobles ('$', '`', '"', '%', controles).
function ConvertTo-RutaComando {
    param([AllowNull()][AllowEmptyString()][string]$Ruta)
    if ([string]::IsNullOrEmpty($Ruta) -or $Ruta -match '[\$`"%\p{Cc}]') {
        $mensaje = 'La ruta ''{0}'' tiene caracteres que el shell de Claude Code podría interpretar ($ ` " %). ' +
            'Configura la statusLine a mano o instala desde otra carpeta.'
        throw ($mensaje -f (Remove-CaracteresControl $Ruta))
    }
    return $Ruta.Replace('\', '/')
}

function New-ComandoLineaEstado {
    param([string]$RutaScript, [string]$RutaPowerShell = (Get-RutaWindowsPowerShell))
    return ('"{0}" -NoProfile -ExecutionPolicy Bypass -File "{1}"' -f (ConvertTo-RutaComando $RutaPowerShell), (ConvertTo-RutaComando $RutaScript))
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

# Igualdad ORDINAL de textos. Ojo: -ceq y -contains comparan con la cultura e ignoran caracteres de
# formato (U+200B, U+202E…): 'a' + [char]0x200B + 'b' -ceq 'ab' es verdadero.
function Test-TextoIdentico {
    param($A, $B)
    return ($A -is [string] -and $B -is [string] -and [string]::Equals($A, $B, [StringComparison]::Ordinal))
}

function Test-NombreIgnorado {
    param([string]$Nombre, [string[]]$Ignorar)
    foreach ($i in $Ignorar) { if (Test-TextoIdentico $Nombre $i) { return $true } }
    return $false
}

function Test-EsNumeroEntero {
    param($Valor)
    return ($Valor -is [int] -or $Valor -is [long] -or $Valor -is [int16] -or $Valor -is [byte] -or $Valor -is [sbyte] -or
        $Valor -is [uint16] -or $Valor -is [uint32] -or $Valor -is [uint64])
}

function Test-EsNumeroComun {
    param($Valor)
    return ((Test-EsNumeroEntero $Valor) -or $Valor -is [double] -or $Valor -is [decimal] -or $Valor -is [single])
}

# Igualdad profunda de dos valores salidos de ConvertFrom-Json (objetos, listas, texto, números, booleanos).
# Una fecha (pwsh 7.0–7.4 convierte el texto ISO en DateTime) o un tipo raro (BigInteger) cuentan como
# NO iguales: al reescribir saldrían en otro formato. -IgnorarEnRaiz omite propiedades del primer nivel.
function Test-JsonEquivalente {
    param($A, $B, [string[]]$IgnorarEnRaiz = @(), [int]$Profundidad = 0)
    if ($Profundidad -gt 100) { return $false }
    if ($null -eq $A -or $null -eq $B) { return ($null -eq $A -and $null -eq $B) }
    if ($A -is [System.Management.Automation.PSCustomObject]) {
        if (-not ($B -is [System.Management.Automation.PSCustomObject])) { return $false }
        $propiedadesA = @($A.PSObject.Properties | Where-Object { -not (Test-NombreIgnorado $_.Name $IgnorarEnRaiz) })
        $propiedadesB = @($B.PSObject.Properties | Where-Object { -not (Test-NombreIgnorado $_.Name $IgnorarEnRaiz) })
        if ($propiedadesA.Count -ne $propiedadesB.Count) { return $false }
        for ($i = 0; $i -lt $propiedadesA.Count; $i++) {
            if (-not (Test-TextoIdentico $propiedadesA[$i].Name $propiedadesB[$i].Name)) { return $false }
            if (-not (Test-JsonEquivalente $propiedadesA[$i].Value $propiedadesB[$i].Value -Profundidad ($Profundidad + 1))) { return $false }
        }
        return $true
    }
    if ($A -is [array]) {
        if (-not ($B -is [array]) -or $A.Count -ne $B.Count) { return $false }
        for ($i = 0; $i -lt $A.Count; $i++) {
            if (-not (Test-JsonEquivalente $A[$i] $B[$i] -Profundidad ($Profundidad + 1))) { return $false }
        }
        return $true
    }
    if ($A -is [string]) { return (Test-TextoIdentico $A $B) }
    if ($A -is [bool]) { return ($B -is [bool] -and $A -eq $B) }
    if ((Test-EsNumeroEntero $A) -and (Test-EsNumeroEntero $B)) { return ([decimal]$A -eq [decimal]$B) }
    if ((Test-EsNumeroComun $A) -and (Test-EsNumeroComun $B)) { return ([double]$A -eq [double]$B) }
    return $false
}

# ¿Lo único que cambió de Antes a Despues es la statusLine? Con -Comando: debe quedar ese comando exacto.
# Con -Comando $null: no debe quedar ninguna statusLine.
function Test-CambioSoloLineaEstado {
    param($Antes, $Despues, $Comando)
    if ($null -eq $Comando) {
        if ($null -ne (Get-Propiedad $Despues @('statusLine'))) { return $false }
    }
    else {
        $actual = Get-Propiedad $Despues @('statusLine', 'command')
        if (-not (Test-TextoIdentico $actual $Comando)) { return $false }
    }
    return (Test-JsonEquivalente $Antes $Despues -IgnorarEnRaiz @('statusLine'))
}

# Texto nuevo de settings.json con nuestra statusLine (o sin ella si -Comando es $null). Verifica ANTES de
# escribir que la ida y vuelta leer → reescribir no cambia nada más; si no es neutra, lanza y no se escribe.
function New-TextoConfiguracion {
    param([AllowNull()][AllowEmptyString()][string]$TextoOriginal, $Comando)
    if ([string]::IsNullOrWhiteSpace($TextoOriginal)) { $TextoOriginal = '{}' }
    $antes = ConvertFrom-JsonSeguro $TextoOriginal
    if (-not ($antes -is [System.Management.Automation.PSCustomObject])) {
        throw 'settings.json no es un objeto JSON válido; no lo toco: corrígelo a mano y vuelve a ejecutar.'
    }
    $configuracion = ConvertFrom-JsonSeguro $TextoOriginal
    if ($null -eq $Comando) { $configuracion = Remove-LineaEstadoDeConfiguracion -Configuracion $configuracion }
    else { $configuracion = Set-LineaEstadoEnConfiguracion -Configuracion $configuracion -Comando $Comando }
    $texto = ConvertTo-JsonConfiguracion -Configuracion $configuracion
    if (-not (Test-CambioSoloLineaEstado -Antes $antes -Despues (ConvertFrom-JsonSeguro $texto) -Comando $Comando)) {
        throw ('Reescribir settings.json cambiaría otros valores (números enormes, fechas…); no lo toco. ' +
            'Usa Windows PowerShell 5.1 o edita la statusLine a mano.')
    }
    return $texto
}

# Nombres de copias de seguridad que sobran (se conservan las N más recientes; el nombre lleva la fecha).
function Select-RespaldosSobrantes {
    param([AllowNull()][string[]]$Nombres, [int]$Conservar = 5)
    return @(@($Nombres) | Where-Object { $_ } | Sort-Object -Descending | Select-Object -Skip $Conservar)
}

#endregion

#region Token, permisos y privacidad del repo

# $null si el texto parece un token fine-grained (github_pat_…); si no, el motivo.
function Test-FormatoTokenPc {
    param([AllowNull()][AllowEmptyString()][string]$Token)
    if ([string]::IsNullOrEmpty($Token)) { return 'El token está vacío.' }
    if ($Token.StartsWith('ghp_', [StringComparison]::Ordinal)) {
        return 'Es un token clásico (ghp_…): da acceso a todos tus repos. Crea uno fine-grained solo para el repo de datos.'
    }
    if (-not $Token.StartsWith('github_pat_', [StringComparison]::Ordinal)) {
        return 'No es un token fine-grained (debe empezar por github_pat_).'
    }
    if ($Token.Length -lt 40) { return 'El token parece demasiado corto.' }
    if ($Token -cnotmatch '\Agithub_pat_[A-Za-z0-9_]+\z') { return 'El token tiene caracteres no válidos (¿se copió con espacios?).' }
    return $null
}

# Valor de una cabecera HTTP sin distinguir mayúsculas (5.1: texto; 7: lista de textos → unidos por ',').
function Get-ValorCabecera {
    param($Cabeceras, [string]$Nombre)
    if ($null -eq $Cabeceras) { return $null }
    foreach ($clave in @($Cabeceras.Keys)) {
        if ([string]$clave -eq $Nombre) { return ((@($Cabeceras[$clave]) | ForEach-Object { [string]$_ }) -join ',') }
    }
    return $null
}

# Veredicto sobre GET /repos/{dueño}/{repo}: Errores (no publicar) y Avisos.
#  - X-OAuth-Scopes con valor: token clásico (los fine-grained no la traen) → error.
#  - private distinto de true → error.   - permissions.push distinto de true → error.
#  - permissions.admin = true → aviso (GitHub puede informar ahí el rol del usuario y no el del token).
function Test-PermisosRepo {
    param($Repo, $Cabeceras)
    $errores = New-Object System.Collections.Generic.List[string]
    $avisos = New-Object System.Collections.Generic.List[string]
    if (-not ($Repo -is [System.Management.Automation.PSCustomObject])) {
        $errores.Add('GitHub no devolvió los datos del repo.')
    }
    else {
        $alcances = Get-ValorCabecera $Cabeceras 'X-OAuth-Scopes'
        if (-not [string]::IsNullOrWhiteSpace($alcances)) {
            $errores.Add('El token es clásico (tiene alcances OAuth): usa uno fine-grained con acceso solo a este repo.')
        }
        $privado = Get-Propiedad $Repo @('private')
        if (-not ($privado -is [bool] -and $privado)) {
            $errores.Add('El repo es PÚBLICO (o GitHub no dice que sea privado): cualquiera vería tu uso. Hazlo privado.')
        }
        $push = Get-Propiedad $Repo @('permissions', 'push')
        if (-not ($push -is [bool] -and $push)) {
            $errores.Add('El token no puede escribir en el repo (falta Contents: Read and write).')
        }
        $admin = Get-Propiedad $Repo @('permissions', 'admin')
        if ($admin -is [bool] -and $admin) {
            $avisos.Add('GitHub indica permiso de administrador (admin). Si el repo es tuyo puede reflejar tu rol; ' +
                'confirma que el token solo tenga Contents: Read and write sobre este repo.')
        }
    }
    return [pscustomobject]@{ Errores = [string[]]$errores.ToArray(); Avisos = [string[]]$avisos.ToArray() }
}

# Caché de la comprobación de privacidad/permisos del repo (repo.json en la carpeta de datos).
function New-CachePrivacidad {
    param([long]$Ahora, [bool]$Apto, [string]$Motivo)
    return [pscustomobject][ordered]@{ comprobado = $Ahora; apto = $Apto; motivo = $Motivo }
}

# Se comprueba como máximo una vez al día si la última vez estaba bien; si no estaba bien, siempre.
function Test-DebeComprobarPrivacidad {
    param($Cache, [long]$Ahora, [long]$IntervaloSegundos = 86400)
    $apto = Get-Propiedad $Cache @('apto')
    $comprobado = ConvertTo-EnteroSeguro (Get-Propiedad $Cache @('comprobado'))
    if (-not ($apto -is [bool] -and $apto) -or $null -eq $comprobado -or $comprobado -gt $Ahora) { return $true }
    return (($Ahora - $comprobado) -ge $IntervaloSegundos)
}

#endregion

#region Lectura acotada

# Lee de un TextReader como máximo $Maximo caracteres; si hay más, devuelve $null (entrada descartada).
function Read-TextoLimitado {
    param([IO.TextReader]$Lector, [int]$Maximo = 1048576)
    $texto = New-Object Text.StringBuilder
    $bufer = New-Object char[] 65536
    while ($true) {
        $leidos = $Lector.Read($bufer, 0, $bufer.Length)
        if ($leidos -le 0) { break }
        $null = $texto.Append($bufer, 0, $leidos)
        if ($texto.Length -gt $Maximo) { return $null }
    }
    return $texto.ToString()
}

#endregion

#region Entrada/salida (archivos y red; las de archivos se prueban en TestDrive)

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
        Privacidad = Join-Path $datos 'repo.json'
    }
}

# JSON pequeño de la carpeta de datos (estado, ajustes, caché); ignora archivos de más de $MaximoBytes.
function Read-ArchivoJson {
    param([string]$Ruta, [long]$MaximoBytes = 65536)
    try {
        if (-not (Test-Path -LiteralPath $Ruta -PathType Leaf)) { return $null }
        if ((Get-Item -LiteralPath $Ruta).Length -gt $MaximoBytes) { return $null }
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

# Toma el pendiente-*.json válido más reciente y BORRA todos. Solo lee los $MaximoArchivos más
# recientes y de como mucho $MaximoBytes cada uno (un uso.json válido ocupa unos 150 bytes).
function Read-UsoPendiente {
    param([string]$Carpeta, [long]$MaximoBytes = 8192, [int]$MaximoArchivos = 20)
    $archivos = @(Get-ChildItem -LiteralPath $Carpeta -Filter 'pendiente-*.json' -File -ErrorAction SilentlyContinue |
            Sort-Object LastWriteTimeUtc -Descending)
    $textos = New-Object System.Collections.Generic.List[string]
    for ($i = 0; $i -lt $archivos.Count; $i++) {
        $archivo = $archivos[$i]
        if ($i -lt $MaximoArchivos -and $archivo.Length -le $MaximoBytes) {
            try { $textos.Add([IO.File]::ReadAllText($archivo.FullName, [Text.Encoding]::UTF8)) } catch { }
        }
        Remove-Item -LiteralPath $archivo.FullName -Force -ErrorAction SilentlyContinue
    }
    return (Select-UsoMasReciente -Textos $textos.ToArray())
}

function Test-PublicacionConfigurada {
    param($Ajustes, $Rutas)
    if (-not $Ajustes.Dueno) { return $false }
    return (Test-Path -LiteralPath $Rutas.Token -PathType Leaf)
}

# Si toca publicar: deja el pendiente, LANZA el publicador y solo después guarda estado.json.
# Claude Code cancela la línea de estado si llega otra actualización: si el estado se guardara antes de
# lanzar, una cancelación en medio dejaría «publicado» sin publicar hasta el siguiente latido.
# Dos líneas casi simultáneas pueden lanzar dos publicadores; el mutex de Publicar.ps1 los serializa
# y el segundo ya no encuentra pendientes (o publica el más nuevo).
function Invoke-PublicacionSiToca {
    param($Modelo, [long]$Ahora, $Ajustes, $Rutas, [string]$ScriptPublicador, [scriptblock]$Lanzador)
    if (-not (Test-PublicacionConfigurada $Ajustes $Rutas)) { return }
    $estado = Read-ArchivoJson $Rutas.Estado
    if (-not (Test-DebePublicar -Modelo $Modelo -Estado $estado -Ahora $Ahora -LatidoSegundos $Ajustes.LatidoSegundos)) { return }
    $aPublicar = Resolve-SemanaConocida -Modelo $Modelo -Estado $estado
    $pendiente = Join-Path $Rutas.Datos ('pendiente-{0}.json' -f [guid]::NewGuid().ToString('N'))
    Write-ArchivoTextoAtomico $pendiente (New-UsoJson -Modelo $aPublicar -Ahora $Ahora)
    $nuevoEstado = New-EstadoPublicacion -Modelo $aPublicar -Ahora $Ahora
    try { & $Lanzador $ScriptPublicador $pendiente }
    catch {
        $reintento = New-EstadoReintento -Estado $nuevoEstado -Ahora $Ahora -LatidoSegundos $Ajustes.LatidoSegundos
        Write-ArchivoTextoAtomico $Rutas.Estado ($reintento | ConvertTo-Json -Compress)
        throw
    }
    Write-ArchivoTextoAtomico $Rutas.Estado ($nuevoEstado | ConvertTo-Json -Compress)
}

function ConvertFrom-SecureStringPlano {
    param([Security.SecureString]$Seguro)
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Seguro)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero) }
}

# Descifra token.dat (DPAPI). El error es genérico: el de ConvertTo-SecureString repite parte del contenido.
function Read-TokenCifrado {
    param([string]$Ruta)
    try { $seguro = ConvertTo-SecureString -String ([IO.File]::ReadAllText($Ruta)).Trim() }
    catch { throw 'No pude descifrar token.dat (¿viene de otro usuario o PC?). Vuelve a ejecutar Instalar.ps1.' }
    return (ConvertFrom-SecureStringPlano $seguro)
}

function Enable-Tls12 {
    if ($PSVersionTable.PSVersion.Major -le 5) {
        [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    }
}

function New-CabecerasGitHub {
    param([string]$Token)
    return @{ Authorization = 'Bearer ' + $Token; Accept = 'application/vnd.github+json'; 'X-GitHub-Api-Version' = '2022-11-28' }
}

# GET /repos/{dueño}/{repo} con cabeceras (para ver X-OAuth-Scopes). Solo https://api.github.com, sin redirecciones.
function Invoke-ConsultaRepo {
    param([string]$Dueno, [string]$Repo, [string]$Token, [string]$AgenteUsuario)
    Enable-Tls12
    $respuesta = Invoke-WebRequest -Method Get -Uri (New-UrlRepo -Dueno $Dueno -Repo $Repo) -UseBasicParsing -TimeoutSec 10 `
        -MaximumRedirection 0 -UserAgent $AgenteUsuario -Headers (New-CabecerasGitHub $Token)
    return [pscustomobject]@{ Repo = ConvertFrom-JsonSeguro ([string]$respuesta.Content); Cabeceras = $respuesta.Headers }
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
    'ConvertFrom-EntradaClaude', 'Test-DebePublicar', 'Resolve-SemanaConocida', 'New-EstadoPublicacion', 'New-EstadoReintento',
    'New-UsoJson', 'New-MensajeCommit', 'Test-UsoJsonValido', 'Select-UsoMasReciente', 'Format-TiempoRestante', 'Format-HoraReinicio', 'Format-LineaEstado',
    'Get-ColorPorcentaje', 'Hide-Secretos', 'Test-NombreGitHub', 'Test-RutaArchivoRepo', 'New-UrlContenidos', 'New-UrlRepo',
    'Get-RutaWindowsPowerShell', 'Select-EjecutablePowerShell', 'New-ComandoLineaEstado', 'Get-EstadoLineaEstado',
    'Set-LineaEstadoEnConfiguracion', 'Remove-LineaEstadoDeConfiguracion', 'ConvertTo-JsonConfiguracion', 'ConvertFrom-JsonSeguro',
    'Test-JsonEquivalente', 'Test-CambioSoloLineaEstado', 'New-TextoConfiguracion', 'Select-RespaldosSobrantes',
    'Test-FormatoTokenPc', 'Get-ValorCabecera', 'Test-PermisosRepo', 'New-CachePrivacidad', 'Test-DebeComprobarPrivacidad',
    'Read-TextoLimitado', 'ConvertTo-EnteroSeguro', 'Get-Propiedad', 'Remove-CaracteresControl',
    'Get-AhoraUnix', 'Get-RutasLaFuerza', 'Read-ArchivoJson', 'Write-ArchivoTextoAtomico', 'Read-UsoPendiente',
    'Test-PublicacionConfigurada', 'Invoke-PublicacionSiToca', 'ConvertFrom-SecureStringPlano', 'Read-TokenCifrado',
    'Enable-Tls12', 'New-CabecerasGitHub', 'Invoke-ConsultaRepo', 'Get-AjustesLaFuerza', 'Write-Registro'
)
