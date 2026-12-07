# Publicar.ps1 — sube uso.json al repo PRIVADO de datos (API de contenidos de GitHub).
#
# Lo lanza LineaDeEstado.ps1 en segundo plano. Un mutex con nombre evita dos publicaciones a la vez.
# Toma el pendiente-*.json más reciente de %APPDATA%\LaFuerza (y descarta los demás), lee el token
# cifrado con DPAPI, hace GET (sha) y PUT. Solo habla con https://api.github.com.
# Resultado al registro local (enmascarado). El token nunca se escribe en ningún lado.

param(
    # Archivo pendiente que motivó este arranque (informativo: se publica el más reciente).
    [string]$Datos
)

$ErrorActionPreference = 'Stop'
$script:AgenteUsuario = 'LaFuerza-PC/0.2 (+linea-de-estado)'
$script:TiempoMaximo = 10

function Get-UsoPendiente {
    param($Rutas)
    $archivos = @(Get-ChildItem -LiteralPath $Rutas.Datos -Filter 'pendiente-*.json' -File -ErrorAction SilentlyContinue)
    $candidatos = foreach ($a in $archivos) {
        $texto = $null
        try { $texto = [IO.File]::ReadAllText($a.FullName, [Text.Encoding]::UTF8) } catch { }
        Remove-Item -LiteralPath $a.FullName -Force -ErrorAction SilentlyContinue
        if ($texto) { $texto }
    }
    return (Select-UsoMasReciente -Textos @($candidatos))
}

function Read-TokenCifrado {
    param([string]$Ruta)
    $cifrado = ([IO.File]::ReadAllText($Ruta)).Trim()
    $seguro = ConvertTo-SecureString -String $cifrado
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($seguro)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero) }
}

function Enable-Tls12 {
    if ($PSVersionTable.PSVersion.Major -le 5) {
        [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    }
}

function Get-CodigoHttp {
    param($RegistroError)
    try {
        $respuesta = $RegistroError.Exception.Response
        if ($null -ne $respuesta) { return [int]$respuesta.StatusCode }
    }
    catch { }
    return 0
}

function Invoke-GitHub {
    param([string]$Metodo, [string]$Url, [string]$Token, $Cuerpo = $null)
    $uri = [uri]$Url
    if ($uri.Scheme -ne 'https' -or $uri.Host -ne 'api.github.com') { throw 'Destino no permitido (solo https://api.github.com).' }
    $parametros = @{
        Method             = $Metodo
        Uri                = $uri
        Headers            = @{
            Authorization          = 'Bearer ' + $Token
            Accept                 = 'application/vnd.github+json'
            'X-GitHub-Api-Version' = '2022-11-28'
        }
        UserAgent          = $script:AgenteUsuario
        TimeoutSec         = $script:TiempoMaximo
        MaximumRedirection = 0
        UseBasicParsing    = $true
    }
    if ($null -ne $Cuerpo) {
        $parametros.Body = (New-Object Text.UTF8Encoding($false)).GetBytes(($Cuerpo | ConvertTo-Json -Compress))
        $parametros.ContentType = 'application/json; charset=utf-8'
    }
    return (Invoke-RestMethod @parametros)
}

# sha actual del archivo, o $null si aún no existe (404).
function Get-ShaActual {
    param([string]$Url, [string]$Token)
    try { return (Invoke-GitHub -Metodo 'GET' -Url $Url -Token $Token).sha }
    catch {
        if ((Get-CodigoHttp $_) -eq 404) { return $null }
        throw
    }
}

function Send-Uso {
    param([string]$Url, [string]$Token, [string]$Rama, [string]$UsoJson, [string]$Sha)
    $cuerpo = [ordered]@{
        message = New-MensajeCommit -UsoJson $UsoJson
        content = [Convert]::ToBase64String((New-Object Text.UTF8Encoding($false)).GetBytes($UsoJson))
        branch  = $Rama
    }
    if ($Sha) { $cuerpo.sha = $Sha }
    $urlPut = $Url.Split('?')[0]
    $null = Invoke-GitHub -Metodo 'PUT' -Url $urlPut -Token $Token -Cuerpo $cuerpo
}

# GET sha + PUT; en 409/422 (sha viejo) relee el sha y reintenta UNA vez.
function Publish-Uso {
    param($Ajustes, [string]$Token, [string]$UsoJson)
    $url = New-UrlContenidos -Dueno $Ajustes.Dueno -Repo $Ajustes.Repo -Ruta $Ajustes.Ruta -Rama $Ajustes.Rama
    try {
        Send-Uso -Url $url -Token $Token -Rama $Ajustes.Rama -UsoJson $UsoJson -Sha (Get-ShaActual $url $Token)
    }
    catch {
        $codigo = Get-CodigoHttp $_
        if ($codigo -ne 409 -and $codigo -ne 422) { throw }
        Send-Uso -Url $url -Token $Token -Rama $Ajustes.Rama -UsoJson $UsoJson -Sha (Get-ShaActual $url $Token)
    }
}

function Get-PistaError {
    param([int]$Codigo)
    switch ($Codigo) {
        401 { return ' (token inválido o vencido: vuelve a ejecutar Instalar.ps1)' }
        403 { return ' (sin permiso: el token necesita Contents: Read and write sobre el repo de datos)' }
        404 { return ' (repo o rama no encontrados, o el token no tiene acceso a ese repo)' }
        default { return '' }
    }
}

function Set-EstadoReintento {
    param($Rutas, $Ajustes)
    $estado = Read-ArchivoJson $Rutas.Estado
    $reintento = New-EstadoReintento -Estado $estado -Ahora (Get-AhoraUnix) -LatidoSegundos $Ajustes.LatidoSegundos
    Write-ArchivoTextoAtomico $Rutas.Estado ($reintento | ConvertTo-Json -Compress)
}

function Invoke-Publicacion {
    param($Rutas)
    $ajustes = Get-AjustesLaFuerza $Rutas
    $uso = Get-UsoPendiente $Rutas
    if (-not $uso) { return }
    $token = $null
    try {
        $token = Read-TokenCifrado $Rutas.Token
        Enable-Tls12
        Publish-Uso -Ajustes $ajustes -Token $token -UsoJson $uso
        Write-Registro -Rutas $Rutas -Mensaje ('publicado: ' + (New-MensajeCommit -UsoJson $uso))
    }
    catch {
        $codigo = Get-CodigoHttp $_
        $mensaje = 'ERROR al publicar (HTTP {0}){1}: {2}' -f $codigo, (Get-PistaError $codigo), $_.Exception.Message
        try { Set-EstadoReintento $Rutas $ajustes } catch { }
        Write-Registro -Rutas $Rutas -Mensaje $mensaje
    }
    finally { $token = $null }
}

# --- Programa principal -------------------------------------------------------------------------
$rutas = $null
$mutex = $null
$tengoCandado = $false
try {
    Import-Module (Join-Path $PSScriptRoot 'LaFuerza.psm1') -Force
    $rutas = Get-RutasLaFuerza
    $mutex = New-Object Threading.Mutex($false, 'Local\LaFuerza-Publicar')
    try { $tengoCandado = $mutex.WaitOne(20000) }
    catch {
        # Mutex abandonado (otro publicador murió con él): ahora es nuestro.
        $abandonado = ($_.Exception -is [Threading.AbandonedMutexException]) -or
                      ($_.Exception.InnerException -is [Threading.AbandonedMutexException])
        if (-not $abandonado) { throw }
        $tengoCandado = $true
    }
    if ($tengoCandado) { Invoke-Publicacion $rutas }
    else { Write-Registro -Rutas $rutas -Mensaje 'otro publicador sigue ocupado; se publicará en la próxima vez' }
}
catch {
    try { Write-Registro -Rutas $rutas -Mensaje ('ERROR inesperado en Publicar.ps1: ' + $_.Exception.Message) } catch { }
}
finally {
    if ($null -ne $mutex) {
        if ($tengoCandado) { try { $mutex.ReleaseMutex() } catch { } }
        $mutex.Dispose()
    }
}
exit 0
