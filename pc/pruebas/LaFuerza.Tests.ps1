#Requires -Modules @{ ModuleName = 'Pester'; ModuleVersion = '5.0' }
# Pruebas de la lógica pura de La Fuerza para PC (módulo LaFuerza.psm1).
# Ejecutar desde la raíz del repo:  Invoke-Pester ./pc/pruebas -Output Detailed

BeforeAll {
    $rutaModulo = Join-Path (Split-Path -Parent $PSScriptRoot) 'LaFuerza.psm1'
    Import-Module $rutaModulo -Force

    # Fecha fija de referencia: 2025-02-01 16:00:00 UTC (sábado).
    $script:Ahora = 1738425600 - 3600 * 2   # 1738418400 = sáb 14:00 UTC
    $script:Utc = [TimeZoneInfo]::Utc
    $script:Esc = [char]27
    $script:Ejecutable = (Get-Process -Id $PID).Path
    $script:Script = Join-Path (Split-Path -Parent $PSScriptRoot) 'LineaDeEstado.ps1'

    function script:Invoke-Linea([string]$Entrada) {
        $info = New-Object Diagnostics.ProcessStartInfo
        $info.FileName = $Ejecutable
        $info.Arguments = '-NoProfile -ExecutionPolicy Bypass -File "{0}"' -f $Script
        $info.UseShellExecute = $false
        $info.RedirectStandardInput = $true
        $info.RedirectStandardOutput = $true
        $info.StandardOutputEncoding = New-Object Text.UTF8Encoding($false)
        # Carpeta personal aislada: no toca los datos reales de quien ejecuta las pruebas.
        $info.EnvironmentVariables['HOME'] = $TestDrive
        $info.EnvironmentVariables['APPDATA'] = Join-Path $TestDrive 'appdata'
        $info.EnvironmentVariables['LOCALAPPDATA'] = Join-Path $TestDrive 'localappdata'
        $info.EnvironmentVariables['XDG_CONFIG_HOME'] = Join-Path $TestDrive 'appdata'
        $info.EnvironmentVariables['XDG_DATA_HOME'] = Join-Path $TestDrive 'localappdata'
        $p = [Diagnostics.Process]::Start($info)
        $bytes = (New-Object Text.UTF8Encoding($false)).GetBytes($Entrada)
        # Si el script deja de leer (tope de stdin), escribir el resto falla: no es un error de la prueba.
        try { $p.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length); $p.StandardInput.Close() } catch { }
        $salida = $p.StandardOutput.ReadToEnd()
        $p.WaitForExit()
        return [pscustomobject]@{ Salida = $salida; Codigo = $p.ExitCode }
    }

    function script:Nueva-Entrada {
        param($Semana, $Sesion, [switch]$SinRateLimits, $Contexto = 42, $Modelo = 'Opus')
        $raiz = [ordered]@{
            model          = @{ display_name = $Modelo }
            workspace      = @{ current_dir = 'C:\proyectos\demo' }
            context_window = @{ used_percentage = $Contexto }
        }
        if (-not $SinRateLimits) {
            $rl = [ordered]@{}
            if ($null -ne $Semana) { $rl.seven_day = $Semana }
            if ($null -ne $Sesion) { $rl.five_hour = $Sesion }
            $raiz.rate_limits = $rl
        }
        return ($raiz | ConvertTo-Json -Depth 8)
    }
}

Describe 'ConvertFrom-EntradaClaude' {
    It 'lee las dos ventanas, el modelo, el directorio y el contexto' {
        $texto = Nueva-Entrada -Semana @{ used_percentage = 41.2; resets_at = 1738857600 } `
                               -Sesion @{ used_percentage = 23.5; resets_at = 1738425600 }
        $m = ConvertFrom-EntradaClaude -Texto $texto -Ahora $Ahora
        $m.Valido | Should -BeTrue
        $m.Modelo | Should -Be 'Opus'
        $m.Directorio | Should -Be 'C:\proyectos\demo'
        $m.Contexto | Should -Be 42
        $m.Semana.Porcentaje | Should -Be 41.2
        $m.Semana.Reinicia | Should -Be 1738857600
        $m.Sesion.Porcentaje | Should -Be 23.5
        $m.Sesion.Reinicia | Should -Be 1738425600
    }

    It 'deja Semana en null si falta seven_day' {
        $texto = Nueva-Entrada -Sesion @{ used_percentage = 10; resets_at = 1738425600 }
        $m = ConvertFrom-EntradaClaude -Texto $texto -Ahora $Ahora
        $m.Semana | Should -BeNullOrEmpty
        $m.Sesion.Porcentaje | Should -Be 10
    }

    It 'deja Sesion en null si falta five_hour' {
        $texto = Nueva-Entrada -Semana @{ used_percentage = 10; resets_at = 1738857600 }
        $m = ConvertFrom-EntradaClaude -Texto $texto -Ahora $Ahora
        $m.Sesion | Should -BeNullOrEmpty
        $m.Semana.Porcentaje | Should -Be 10
    }

    It 'deja ambas ventanas en null si falta rate_limits entero' {
        $m = ConvertFrom-EntradaClaude -Texto (Nueva-Entrada -SinRateLimits) -Ahora $Ahora
        $m.Valido | Should -BeTrue
        $m.Semana | Should -BeNullOrEmpty
        $m.Sesion | Should -BeNullOrEmpty
        $m.Modelo | Should -Be 'Opus'
    }

    It 'acepta rate_limits igual a null' {
        $m = ConvertFrom-EntradaClaude -Texto '{"rate_limits":null}' -Ahora $Ahora
        $m.Valido | Should -BeTrue
        $m.Semana | Should -BeNullOrEmpty
    }

    It 'deja el contexto en null si falta context_window' {
        $m = ConvertFrom-EntradaClaude -Texto '{"model":{"display_name":"Sonnet"}}' -Ahora $Ahora
        $m.Contexto | Should -BeNullOrEmpty
        $m.Modelo | Should -Be 'Sonnet'
    }

    It 'acota porcentajes fuera de rango a 0..100' {
        $texto = Nueva-Entrada -Semana @{ used_percentage = 150; resets_at = 1738857600 } `
                               -Sesion @{ used_percentage = -5; resets_at = 1738425600 } -Contexto 120
        $m = ConvertFrom-EntradaClaude -Texto $texto -Ahora $Ahora
        $m.Semana.Porcentaje | Should -Be 100
        $m.Sesion.Porcentaje | Should -Be 0
        $m.Contexto | Should -Be 100
    }

    It 'descarta la ventana si el porcentaje no es numérico: <Valor>' -ForEach @(
        @{ Valor = '"cuarenta"' }, @{ Valor = 'true' }, @{ Valor = '{}' }, @{ Valor = '[]' }, @{ Valor = 'null' }, @{ Valor = '"41"' }
    ) {
        $texto = '{"rate_limits":{"seven_day":{"used_percentage":' + $Valor + ',"resets_at":1738857600}}}'
        $m = ConvertFrom-EntradaClaude -Texto $texto -Ahora $Ahora
        $m.Valido | Should -BeTrue
        $m.Semana | Should -BeNullOrEmpty
    }

    It 'descarta la ventana si resets_at falta o no es numérico' {
        $m = ConvertFrom-EntradaClaude -Texto '{"rate_limits":{"seven_day":{"used_percentage":5}}}' -Ahora $Ahora
        $m.Semana | Should -BeNullOrEmpty
        $m = ConvertFrom-EntradaClaude -Texto '{"rate_limits":{"seven_day":{"used_percentage":5,"resets_at":"mañana"}}}' -Ahora $Ahora
        $m.Semana | Should -BeNullOrEmpty
    }

    It 'trunca resets_at decimal a entero' {
        $m = ConvertFrom-EntradaClaude -Texto '{"rate_limits":{"seven_day":{"used_percentage":5,"resets_at":1738857600.9}}}' -Ahora $Ahora
        $m.Semana.Reinicia | Should -Be 1738857600
        $m.Semana.Reinicia | Should -BeOfType [long]
    }

    It 'descarta una ventana cuyo reinicio ya pasó' {
        $texto = Nueva-Entrada -Semana @{ used_percentage = 41; resets_at = 1738857600 } `
                               -Sesion @{ used_percentage = 90; resets_at = ($Ahora - 1) }
        $m = ConvertFrom-EntradaClaude -Texto $texto -Ahora $Ahora
        $m.Sesion | Should -BeNullOrEmpty
        $m.Semana.Porcentaje | Should -Be 41
    }

    It 'descarta una ventana que reinicia justo ahora' {
        $m = ConvertFrom-EntradaClaude -Texto ('{"rate_limits":{"seven_day":{"used_percentage":5,"resets_at":' + $Ahora + '}}}') -Ahora $Ahora
        $m.Semana | Should -BeNullOrEmpty
        $m = ConvertFrom-EntradaClaude -Texto ('{"rate_limits":{"seven_day":{"used_percentage":5,"resets_at":' + ($Ahora + 1) + '}}}') -Ahora $Ahora
        $m.Semana.Reinicia | Should -Be ($Ahora + 1)
    }

    It 'descarta resets_at = 0 aunque Ahora sea 0' {
        $m = ConvertFrom-EntradaClaude -Texto '{"rate_limits":{"seven_day":{"used_percentage":5,"resets_at":0}}}' -Ahora 0
        $m.Semana | Should -BeNullOrEmpty
    }

    # Mismo tope que app/.../datos/LectorDeUso.kt (MAX_SEGUNDOS = 9999-12-31T23:59:59Z).
    It 'acepta resets_at en el tope del celular (253402300799)' {
        $m = ConvertFrom-EntradaClaude -Texto '{"rate_limits":{"seven_day":{"used_percentage":5,"resets_at":253402300799}}}' -Ahora $Ahora
        $m.Semana.Reinicia | Should -Be 253402300799
    }

    It 'trata como ausente una ventana con resets_at fuera de rango: <Valor>' -ForEach @(
        @{ Valor = '253402300800' }, @{ Valor = '1e15' }, @{ Valor = '1e19' }, @{ Valor = '1e300' }, @{ Valor = '-5' }
    ) {
        $texto = '{"rate_limits":{"seven_day":{"used_percentage":5,"resets_at":' + $Valor + '},"five_hour":{"used_percentage":7,"resets_at":1738425600}}}'
        { ConvertFrom-EntradaClaude -Texto $texto -Ahora $Ahora } | Should -Not -Throw
        $m = ConvertFrom-EntradaClaude -Texto $texto -Ahora $Ahora
        $m.Semana | Should -BeNullOrEmpty
        $m.Sesion.Porcentaje | Should -Be 7
    }

    It 'ConvertTo-EnteroSeguro no lanza con números que no caben en Int64' {
        ConvertTo-EnteroSeguro 1e19 | Should -BeNullOrEmpty
        ConvertTo-EnteroSeguro 41.7 | Should -Be 41
    }

    It 'no lanza con JSON roto ni texto vacío: <Texto>' -ForEach @(
        @{ Texto = '{"rate_limits": {' }, @{ Texto = '' }, @{ Texto = '   ' }, @{ Texto = 'hola' }, @{ Texto = '[1,2]' }, @{ Texto = '42' }
    ) {
        { ConvertFrom-EntradaClaude -Texto $Texto -Ahora $Ahora } | Should -Not -Throw
        $m = ConvertFrom-EntradaClaude -Texto $Texto -Ahora $Ahora
        $m.Semana | Should -BeNullOrEmpty
        $m.Sesion | Should -BeNullOrEmpty
    }

    It 'marca como no válido el JSON roto' {
        (ConvertFrom-EntradaClaude -Texto '{roto' -Ahora $Ahora).Valido | Should -BeFalse
    }

    It 'acepta texto nulo' {
        { ConvertFrom-EntradaClaude -Texto $null -Ahora $Ahora } | Should -Not -Throw
    }
}

Describe 'Test-DebePublicar' {
    BeforeAll {
        function script:Nuevo-Modelo($pSemana, $rSemana, $pSesion, $rSesion) {
            $semana = $null; $sesion = $null
            if ($null -ne $pSemana) { $semana = [pscustomobject]@{ Porcentaje = [double]$pSemana; Reinicia = [long]$rSemana } }
            if ($null -ne $pSesion) { $sesion = [pscustomobject]@{ Porcentaje = [double]$pSesion; Reinicia = [long]$rSesion } }
            [pscustomobject]@{ Valido = $true; Modelo = 'Opus'; Directorio = $null; Contexto = $null; Semana = $semana; Sesion = $sesion }
        }
        $script:Base = Nuevo-Modelo 41.2 1738857600 23.5 1738425600
        $script:EstadoBase = New-EstadoPublicacion -Modelo $Base -Ahora $Ahora
    }

    It 'publica si no hay estado previo' {
        Test-DebePublicar -Modelo $Base -Estado $null -Ahora $Ahora | Should -BeTrue
    }

    It 'no publica si nada cambió y no pasó el latido' {
        Test-DebePublicar -Modelo $Base -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeFalse
    }

    It 'no publica si solo cambian decimales del mismo entero' {
        $m = Nuevo-Modelo 41.9 1738857600 23.1 1738425600
        Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeFalse
    }

    It 'publica si cambia el entero de semana' {
        $m = Nuevo-Modelo 42.0 1738857600 23.5 1738425600
        Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeTrue
    }

    It 'publica si cambia el entero de sesión' {
        $m = Nuevo-Modelo 41.2 1738857600 24.0 1738425600
        Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeTrue
    }

    It 'publica si cambia reinicia de semana' {
        $m = Nuevo-Modelo 41.2 1739462400 23.5 1738425600
        Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeTrue
    }

    It 'publica si cambia reinicia de sesión' {
        $m = Nuevo-Modelo 41.2 1738857600 23.5 1738443600
        Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeTrue
    }

    It 'publica si una ventana desaparece (pasa a null)' {
        $m = Nuevo-Modelo 41.2 1738857600 $null $null
        Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeTrue
    }

    It 'publica por latido a los 30 min exactos' {
        Test-DebePublicar -Modelo $Base -Estado $EstadoBase -Ahora ($Ahora + 1800) | Should -BeTrue
    }

    It 'no publica a los 29 min 59 s' {
        Test-DebePublicar -Modelo $Base -Estado $EstadoBase -Ahora ($Ahora + 1799) | Should -BeFalse
    }

    It 'respeta un latido configurable' {
        Test-DebePublicar -Modelo $Base -Estado $EstadoBase -Ahora ($Ahora + 600) -LatidoSegundos 600 | Should -BeTrue
    }

    It 'nunca publica si no hay ninguna ventana (no borra el dato del celular)' {
        $m = Nuevo-Modelo $null $null $null $null
        Test-DebePublicar -Modelo $m -Estado $null -Ahora $Ahora | Should -BeFalse
        Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 99999) | Should -BeFalse
    }

    It 'funciona con un estado leído desde JSON' {
        $estadoJson = ($EstadoBase | ConvertTo-Json) | ConvertFrom-Json
        Test-DebePublicar -Modelo $Base -Estado $estadoJson -Ahora ($Ahora + 60) | Should -BeFalse
    }

    It 'publica si el estado está corrupto (sin campos)' {
        Test-DebePublicar -Modelo $Base -Estado ([pscustomobject]@{}) -Ahora $Ahora | Should -BeTrue
    }

    It 'New-EstadoReintento adelanta el latido para reintentar en 5 min' {
        $e = New-EstadoReintento -Estado $EstadoBase -Ahora ($Ahora + 100) -LatidoSegundos 1800 -EsperaSegundos 300
        Test-DebePublicar -Modelo $Base -Estado $e -Ahora ($Ahora + 399) | Should -BeFalse
        Test-DebePublicar -Modelo $Base -Estado $e -Ahora ($Ahora + 400) | Should -BeTrue
    }

    It 'New-EstadoReintento usa por defecto latido de 30 min y espera de 5 min' {
        $e = New-EstadoReintento -Estado $EstadoBase -Ahora ($Ahora + 100)
        $e.ultimaPublicacion | Should -Be ($Ahora + 100 - 1800 + 300)
        $e.porcentajeSemana | Should -Be 41.2
    }

    It 'guarda el porcentaje de semana con decimales en el estado' {
        $EstadoBase.porcentajeSemana | Should -Be 41.2
        $EstadoBase.semana | Should -Be 41
    }

    Context 'reinicio semanal: la semana deja de venir' {
        It 'no trata «semana ausente» como cambio si el estado conoce la última semana' {
            $m = Nuevo-Modelo $null $null 23.5 1738425600
            Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeFalse
        }

        It 'publica por latido o por la sesión, y vuelve a publicar la última semana conocida' {
            $m = Nuevo-Modelo $null $null 30 1738425600
            Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 60) | Should -BeTrue
            $aPublicar = Resolve-SemanaConocida -Modelo $m -Estado $EstadoBase
            New-UsoJson -Modelo $aPublicar -Ahora 1738420000 |
                Should -BeExactly '{"version":1,"semana":{"porcentaje":41.2,"reinicia":1738857600},"sesion":{"porcentaje":30,"reinicia":1738425600},"actualizado":1738420000}'
        }

        It 'funciona con un estado leído de JSON y con el formato viejo (sin porcentajeSemana)' {
            $viejo = '{"semana":41,"sesion":23,"reiniciaSemana":1738857600,"reiniciaSesion":1738425600,"ultimaPublicacion":1}' | ConvertFrom-Json
            $m = Nuevo-Modelo $null $null 23.5 1738425600
            $r = Resolve-SemanaConocida -Modelo $m -Estado $viejo
            $r.Semana.Porcentaje | Should -Be 41
            $r.Semana.Reinicia | Should -Be 1738857600
            $r.Sesion.Porcentaje | Should -Be 23.5
        }

        It 'no inventa semana si el estado no la tiene' {
            $sinSemana = New-EstadoPublicacion -Modelo (Nuevo-Modelo $null $null 23.5 1738425600) -Ahora $Ahora
            $m = Nuevo-Modelo $null $null 23.5 1738425600
            (Resolve-SemanaConocida -Modelo $m -Estado $sinSemana).Semana | Should -BeNullOrEmpty
            (Resolve-SemanaConocida -Modelo $m -Estado $null).Semana | Should -BeNullOrEmpty
        }

        It 'no inventa semana si al estado le falta el reinicio o el porcentaje' {
            $m = Nuevo-Modelo $null $null 23.5 1738425600
            (Resolve-SemanaConocida -Modelo $m -Estado ([pscustomobject]@{ porcentajeSemana = 41.2; semana = 41 })).Semana | Should -BeNullOrEmpty
            (Resolve-SemanaConocida -Modelo $m -Estado ([pscustomobject]@{ reiniciaSemana = 1738857600 })).Semana | Should -BeNullOrEmpty
        }

        It 'prefiere la semana que trae Claude Code' {
            (Resolve-SemanaConocida -Modelo $Base -Estado (New-EstadoPublicacion -Modelo (Nuevo-Modelo 10 1 1 1) -Ahora 1)).Semana.Porcentaje |
                Should -Be 41.2
        }

        It 'no modifica el modelo original' {
            $m = Nuevo-Modelo $null $null 23.5 1738425600
            $null = Resolve-SemanaConocida -Modelo $m -Estado $EstadoBase
            $m.Semana | Should -BeNullOrEmpty
        }

        It 'sigue sin publicar si no viene ninguna ventana' {
            $m = Nuevo-Modelo $null $null $null $null
            Test-DebePublicar -Modelo $m -Estado $EstadoBase -Ahora ($Ahora + 99999) | Should -BeFalse
        }
    }
}

Describe 'Invoke-PublicacionSiToca (orden de escritura)' {
    BeforeEach {
        $carpeta = Join-Path $TestDrive ([guid]::NewGuid().ToString('N'))
        $null = New-Item -ItemType Directory -Path $carpeta
        $script:Rutas = [pscustomobject]@{
            Datos = $carpeta; Estado = Join-Path $carpeta 'estado.json'; Token = Join-Path $carpeta 'token.dat'
            Registro = Join-Path $carpeta 'registro.txt'
        }
        Set-Content -LiteralPath $Rutas.Token -Value 'x'
        $script:Ajustes = [pscustomobject]@{ Dueno = 'yo'; LatidoSegundos = 1800 }
        $script:ModeloP = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto '{"rate_limits":{"seven_day":{"used_percentage":41.2,"resets_at":1738857600}}}'
    }

    It 'lanza el publicador ANTES de guardar estado.json (si cancelan el script, no se pierde la publicación)' {
        $visto = @{}
        $rutaEstado = $Rutas.Estado
        $lanzador = { param($Script, $Datos) $visto.EstadoExistia = Test-Path -LiteralPath $rutaEstado; $visto.Pendiente = Test-Path -LiteralPath $Datos }.GetNewClosure()
        Invoke-PublicacionSiToca -Modelo $ModeloP -Ahora $Ahora -Ajustes $Ajustes -Rutas $Rutas -ScriptPublicador 'P.ps1' -Lanzador $lanzador
        $visto.EstadoExistia | Should -BeFalse
        $visto.Pendiente | Should -BeTrue
        (Get-Content -LiteralPath $Rutas.Estado -Raw | ConvertFrom-Json).semana | Should -Be 41
    }

    It 'no relanza mientras el estado diga que ya se publicó' {
        $cuenta = @{ N = 0 }
        $lanzador = { param($Script, $Datos) $cuenta.N++ }.GetNewClosure()
        Invoke-PublicacionSiToca -Modelo $ModeloP -Ahora $Ahora -Ajustes $Ajustes -Rutas $Rutas -ScriptPublicador 'P.ps1' -Lanzador $lanzador
        Invoke-PublicacionSiToca -Modelo $ModeloP -Ahora ($Ahora + 5) -Ajustes $Ajustes -Rutas $Rutas -ScriptPublicador 'P.ps1' -Lanzador $lanzador
        $cuenta.N | Should -Be 1
    }

    It 'si el lanzamiento falla, guarda un estado de reintento y relanza la excepción' {
        $lanzador = { param($Script, $Datos) throw 'no arrancó' }
        { Invoke-PublicacionSiToca -Modelo $ModeloP -Ahora $Ahora -Ajustes $Ajustes -Rutas $Rutas -ScriptPublicador 'P.ps1' -Lanzador $lanzador } |
            Should -Throw '*no arrancó*'
        $e = Get-Content -LiteralPath $Rutas.Estado -Raw | ConvertFrom-Json
        $e.semana | Should -Be 41
        $e.ultimaPublicacion | Should -Be ($Ahora - 1800 + 300)
    }

    It 'no hace nada si falta el dueño o el token' {
        $cuenta = @{ N = 0 }
        $lanzador = { param($Script, $Datos) $cuenta.N++ }.GetNewClosure()
        Invoke-PublicacionSiToca -Modelo $ModeloP -Ahora $Ahora -Ajustes ([pscustomobject]@{ Dueno = $null; LatidoSegundos = 1800 }) -Rutas $Rutas -ScriptPublicador 'P.ps1' -Lanzador $lanzador
        Remove-Item -LiteralPath $Rutas.Token
        Invoke-PublicacionSiToca -Modelo $ModeloP -Ahora $Ahora -Ajustes $Ajustes -Rutas $Rutas -ScriptPublicador 'P.ps1' -Lanzador $lanzador
        $cuenta.N | Should -Be 0
        Test-Path -LiteralPath $Rutas.Estado | Should -BeFalse
    }

    It 'en el reinicio semanal publica la última semana conocida, no null' {
        $lanzador = { param($Script, $Datos) }
        Invoke-PublicacionSiToca -Modelo $ModeloP -Ahora $Ahora -Ajustes $Ajustes -Rutas $Rutas -ScriptPublicador 'P.ps1' -Lanzador $lanzador
        Get-ChildItem -LiteralPath $Rutas.Datos -Filter 'pendiente-*.json' | Remove-Item
        $soloSesion = ConvertFrom-EntradaClaude -Ahora ($Ahora + 60) -Texto '{"rate_limits":{"five_hour":{"used_percentage":3,"resets_at":1738440000}}}'
        Invoke-PublicacionSiToca -Modelo $soloSesion -Ahora ($Ahora + 60) -Ajustes $Ajustes -Rutas $Rutas -ScriptPublicador 'P.ps1' -Lanzador $lanzador
        $pendiente = Get-ChildItem -LiteralPath $Rutas.Datos -Filter 'pendiente-*.json' | Select-Object -First 1
        $uso = Get-Content -LiteralPath $pendiente.FullName -Raw | ConvertFrom-Json
        $uso.semana.porcentaje | Should -Be 41.2
        $uso.semana.reinicia | Should -Be 1738857600
        $uso.sesion.porcentaje | Should -Be 3
    }
}

Describe 'New-UsoJson' {
    It 'genera exactamente el formato del contrato' {
        $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto (Nueva-Entrada `
            -Semana @{ used_percentage = 41.2; resets_at = 1738857600 } `
            -Sesion @{ used_percentage = 23.5; resets_at = 1738425600 })
        New-UsoJson -Modelo $m -Ahora 1738420000 |
            Should -BeExactly '{"version":1,"semana":{"porcentaje":41.2,"reinicia":1738857600},"sesion":{"porcentaje":23.5,"reinicia":1738425600},"actualizado":1738420000}'
    }

    It 'pone null en las ventanas ausentes' {
        $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto (Nueva-Entrada -Semana @{ used_percentage = 7; resets_at = 1738857600 })
        New-UsoJson -Modelo $m -Ahora 1738420000 |
            Should -BeExactly '{"version":1,"semana":{"porcentaje":7,"reinicia":1738857600},"sesion":null,"actualizado":1738420000}'
    }

    It 'redondea a dos decimales con punto (cultura invariante)' {
        $culturaPrevia = [Threading.Thread]::CurrentThread.CurrentCulture
        try {
            [Threading.Thread]::CurrentThread.CurrentCulture = [Globalization.CultureInfo]::GetCultureInfo('es-ES')
            $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto '{"rate_limits":{"five_hour":{"used_percentage":33.33333,"resets_at":1738425600}}}'
            New-UsoJson -Modelo $m -Ahora 1738420000 |
                Should -BeExactly '{"version":1,"semana":null,"sesion":{"porcentaje":33.33,"reinicia":1738425600},"actualizado":1738420000}'
        }
        finally { [Threading.Thread]::CurrentThread.CurrentCulture = $culturaPrevia }
    }

    # Truncar (no redondear) a 2 decimales, igual que la app: 99.999 no debe verse como 100.
    It 'trunca el porcentaje a dos decimales: <Valor> -> <Esperado>' -ForEach @(
        @{ Valor = 99.999; Esperado = '99.99' }, @{ Valor = 0.29; Esperado = '0.29' }, @{ Valor = 41.2; Esperado = '41.2' }
        @{ Valor = 33.33333; Esperado = '33.33' }, @{ Valor = 100; Esperado = '100' }, @{ Valor = 0; Esperado = '0' }
        @{ Valor = 0.005; Esperado = '0' }, @{ Valor = 57.6; Esperado = '57.6' }, @{ Valor = 1.1; Esperado = '1.1' }
    ) {
        $m = [pscustomobject]@{ Semana = [pscustomobject]@{ Porcentaje = [double]$Valor; Reinicia = 5 }; Sesion = $null }
        New-UsoJson -Modelo $m -Ahora 7 | Should -BeExactly ('{"version":1,"semana":{"porcentaje":' + $Esperado + ',"reinicia":5},"sesion":null,"actualizado":7}')
    }

    It 'produce JSON válido con enteros en reinicia y actualizado' {
        $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto (Nueva-Entrada -Semana @{ used_percentage = 1; resets_at = 1738857600.7 })
        $o = New-UsoJson -Modelo $m -Ahora 1738420000.9 | ConvertFrom-Json
        $o.version | Should -Be 1
        $o.semana.reinicia | Should -Be 1738857600
        $o.actualizado | Should -Be 1738420000
        ($o.semana.reinicia -is [long] -or $o.semana.reinicia -is [int]) | Should -BeTrue
    }

    It 'cabe en 4 KiB' {
        $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto (Nueva-Entrada -Semana @{ used_percentage = 99.99; resets_at = 1738857600 } -Sesion @{ used_percentage = 99.99; resets_at = 1738425600 })
        [Text.Encoding]::UTF8.GetByteCount((New-UsoJson -Modelo $m -Ahora $Ahora)) | Should -BeLessThan 4096
    }
}

Describe 'New-MensajeCommit' {
    It 'usa el entero de la semana' {
        New-MensajeCommit -UsoJson '{"version":1,"semana":{"porcentaje":41.7,"reinicia":1},"sesion":null,"actualizado":1}' |
            Should -BeExactly 'uso: semana 41 %'
    }
    It 'indica cuando no hay semana' {
        New-MensajeCommit -UsoJson '{"version":1,"semana":null,"sesion":null,"actualizado":1}' | Should -BeExactly 'uso: semana sin dato'
    }
    It 'no lanza con JSON roto' {
        New-MensajeCommit -UsoJson '{roto' | Should -BeExactly 'uso: semana sin dato'
    }
}

Describe 'Format-TiempoRestante' {
    It '<Segundos> s -> <Esperado>' -ForEach @(
        @{ Segundos = 7800; Esperado = '2 h 10 min' }
        @{ Segundos = 7200; Esperado = '2 h' }
        @{ Segundos = 2700; Esperado = '45 min' }
        @{ Segundos = 59; Esperado = '<1 min' }
        @{ Segundos = 60; Esperado = '1 min' }
        @{ Segundos = 1; Esperado = '<1 min' }
        @{ Segundos = 0; Esperado = 'ahora' }
        @{ Segundos = -30; Esperado = 'ahora' }
        @{ Segundos = 273600; Esperado = '3 d 4 h' }
        @{ Segundos = 86400; Esperado = '1 d' }
        @{ Segundos = 3659; Esperado = '1 h' }
    ) {
        Format-TiempoRestante -Segundos $Segundos | Should -BeExactly $Esperado
    }
}

Describe 'Format-HoraReinicio' {
    It 'usa días en español y la zona indicada' {
        # 1738857600 = jueves 2025-02-06 16:00 UTC
        Format-HoraReinicio -SegundosUnix 1738857600 -Zona $Utc | Should -BeExactly 'jue 16:00'
    }
    It 'convierte a otra zona horaria' {
        $zona = [TimeZoneInfo]::CreateCustomTimeZone('prueba-5', [TimeSpan]::FromHours(-5), 'prueba', 'prueba')
        Format-HoraReinicio -SegundosUnix 1738857600 -Zona $zona | Should -BeExactly 'jue 11:00'
    }
    It 'escribe miércoles y sábado con tilde' {
        Format-HoraReinicio -SegundosUnix 1738771200 -Zona $Utc | Should -BeExactly 'mié 16:00'
        Format-HoraReinicio -SegundosUnix 1738425600 -Zona $Utc | Should -BeExactly 'sáb 16:00'
    }
}

Describe 'Format-LineaEstado' {
    BeforeAll {
        $script:Completo = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto (Nueva-Entrada `
            -Semana @{ used_percentage = 41.2; resets_at = 1738857600 } `
            -Sesion @{ used_percentage = 23.5; resets_at = ($Ahora + 7800) })
    }

    It 'arma la línea completa sin colores' {
        Format-LineaEstado -Modelo $Completo -Ahora $Ahora -Zona $Utc -Colores:$false |
            Should -BeExactly 'Opus · ctx 42% · Semana 41% (reinicia jue 16:00) · Sesión 23% (2 h 10 min)'
    }

    It 'es una sola línea' {
        $l = Format-LineaEstado -Modelo $Completo -Ahora $Ahora -Zona $Utc -Colores:$true
        $l | Should -Not -Match "[\r\n]"
    }

    It 'pinta verde por debajo de 70' {
        $l = Format-LineaEstado -Modelo $Completo -Ahora $Ahora -Zona $Utc -Colores:$true
        $l.Contains("Semana $Esc[32m41%$Esc[0m") | Should -BeTrue
        $l.Contains("ctx $Esc[32m42%$Esc[0m") | Should -BeTrue
    }

    It 'elige el color por umbral: <Valor> -> <Codigo>' -ForEach @(
        @{ Valor = 69.9; Codigo = '32' }, @{ Valor = 70; Codigo = '33' }, @{ Valor = 89.9; Codigo = '33' }, @{ Valor = 90; Codigo = '31' }, @{ Valor = 100; Codigo = '31' }
    ) {
        Get-ColorPorcentaje -Porcentaje $Valor | Should -BeExactly "$Esc[$($Codigo)m"
    }

    It 'omite lo que falta y avisa si no hay datos de uso' {
        $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto '{"model":{"display_name":"Sonnet"}}'
        Format-LineaEstado -Modelo $m -Ahora $Ahora -Zona $Utc -Colores:$false | Should -BeExactly 'Sonnet · uso: sin datos aún'
    }

    It 'muestra solo la semana si falta la sesión' {
        $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto (Nueva-Entrada -Contexto $null -Semana @{ used_percentage = 95; resets_at = 1738857600 })
        Format-LineaEstado -Modelo $m -Ahora $Ahora -Zona $Utc -Colores:$false | Should -BeExactly 'Opus · Semana 95% (reinicia jue 16:00)'
    }

    It 'da algo mínimo con un modelo vacío (JSON roto)' {
        $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto '{roto'
        Format-LineaEstado -Modelo $m -Ahora $Ahora -Zona $Utc -Colores:$false | Should -BeExactly 'Claude · uso: sin datos aún'
    }

    It 'no deja pasar secuencias de control en el nombre del modelo' {
        $m = ConvertFrom-EntradaClaude -Ahora $Ahora -Texto ('{"model":{"display_name":"Op\u001b[2Jus\nX"}}')
        $l = Format-LineaEstado -Modelo $m -Ahora $Ahora -Zona $Utc -Colores:$false
        $l | Should -Not -Match '[\x00-\x1f]'
    }

    It 'quita controles C0, DEL, C1, bidi y separadores de línea del nombre: <Nombre>' -ForEach @(
        @{ Nombre = 'U+001F'; Codigo = 0x1F }, @{ Nombre = 'DEL'; Codigo = 0x7F }, @{ Nombre = 'CSI de 8 bits'; Codigo = 0x9B }
        @{ Nombre = 'OSC de 8 bits'; Codigo = 0x9D }, @{ Nombre = 'inversión bidi'; Codigo = 0x202E }
        @{ Nombre = 'aislamiento bidi'; Codigo = 0x2066 }, @{ Nombre = 'separador de línea'; Codigo = 0x2028 }
        @{ Nombre = 'separador de párrafo'; Codigo = 0x2029 }, @{ Nombre = 'ancho cero'; Codigo = 0x200B }
    ) {
        $nombre = 'Op' + [char]$Codigo + 'us'
        $m = [pscustomobject]@{ Modelo = $nombre; Contexto = $null; Semana = $null; Sesion = $null }
        $l = Format-LineaEstado -Modelo $m -Ahora $Ahora -Zona $Utc -Colores:$false
        # Comparación ordinal: -ceq / -BeExactly usan la cultura e ignoran los caracteres de formato (U+202E, U+200B…).
        [string]::Equals($l, 'Opus · uso: sin datos aún', [StringComparison]::Ordinal) | Should -BeTrue
    }

    It 'Remove-CaracteresControl conserva acentos, eñes y emoji' {
        $texto = 'Ñandú é ' + [char]::ConvertFromUtf32(0x1F600)
        Remove-CaracteresControl $texto | Should -BeExactly $texto
    }

    It 'corta el nombre a 40 caracteres visibles sin partir pares sustitutos' {
        $m = [pscustomobject]@{ Modelo = ('a' * 41); Contexto = $null; Semana = $null; Sesion = $null }
        Format-LineaEstado -Modelo $m -Ahora $Ahora -Zona $Utc -Colores:$false | Should -BeExactly (('a' * 40) + ' · uso: sin datos aún')
        $cara = [char]::ConvertFromUtf32(0x1F600)
        $m.Modelo = ('a' * 39) + $cara + 'b'
        Format-LineaEstado -Modelo $m -Ahora $Ahora -Zona $Utc -Colores:$false | Should -BeExactly (('a' * 39) + $cara + ' · uso: sin datos aún')
        $m.Modelo = ('a' * 40)
        Format-LineaEstado -Modelo $m -Ahora $Ahora -Zona $Utc -Colores:$false | Should -BeExactly (('a' * 40) + ' · uso: sin datos aún')
    }
}

Describe 'Hide-Secretos' {
    # Los tokens de prueba se arman en tiempo de ejecución para que ningún escáner de secretos los confunda con reales.
    It 'tapa <Prefijo>' -ForEach @(
        @{ Prefijo = 'github_pat_'; Resto = '11ABCDEFG0123456789_abcdefXYZ' }
        @{ Prefijo = 'ghp_'; Resto = 'FALSO' + ('0' * 31) }
        @{ Prefijo = 'sk-ant-'; Resto = 'api03-FALSO_x-000000' }
    ) {
        $Token = $Prefijo + $Resto
        $r = Hide-Secretos -Texto "Error con Authorization: Bearer $Token al publicar"
        $r | Should -Not -BeLike "*$Token*"
        $r | Should -BeLike "*$Prefijo***** al publicar"
    }
    It 'tapa varios secretos en el mismo texto' {
        $r = Hide-Secretos -Texto ('a gh' + 'p_xxxxxxxx b sk-' + 'ant-yyyy c')
        $r | Should -BeExactly 'a ghp_**** b sk-ant-**** c'
    }
    It 'deja intacto el texto sin secretos y acepta null' {
        Hide-Secretos -Texto 'PUT 200 semana 41' | Should -BeExactly 'PUT 200 semana 41'
        Hide-Secretos -Texto $null | Should -BeExactly ''
    }
}

Describe 'Direcciones y nombres' {
    # Mismas reglas que app/.../almacen/ValidadorDeOrigen.kt.
    It 'dueño válido: <Valor>' -ForEach @(
        @{ Valor = 'yo' }, @{ Valor = 'mi-usuario1' }, @{ Valor = 'A' }, @{ Valor = ('a' * 39) }, @{ Valor = 'a-b-c' }
    ) {
        Test-NombreGitHub -Valor $Valor -Tipo Dueno | Should -BeTrue
    }

    It 'dueño inválido: <Nombre>' -ForEach @(
        @{ Nombre = 'guion bajo'; Valor = 'mi_usuario' }, @{ Nombre = 'punto'; Valor = 'mi.usuario' }
        @{ Nombre = 'guion al inicio'; Valor = '-yo' }, @{ Nombre = 'guion al final'; Valor = 'yo-' }
        @{ Nombre = '40 caracteres'; Valor = ('a' * 40) }, @{ Nombre = 'vacío'; Valor = '' }
        @{ Nombre = 'salto de línea final'; Valor = "yo`n" }, @{ Nombre = 'barra'; Valor = 'yo/x' }
        @{ Nombre = 'arroba'; Valor = 'yo@evil.com' }, @{ Nombre = 'espacio'; Valor = 'a b' }
    ) {
        Test-NombreGitHub -Valor $Valor -Tipo Dueno | Should -BeFalse
    }

    It 'dueño inválido si empieza por <Valor>' -ForEach @(@{ Valor = '_yo' }, @{ Valor = '.yo' }) {
        Test-NombreGitHub -Valor $Valor -Tipo Dueno | Should -BeFalse
    }

    It 'repo válido: <Valor>' -ForEach @(
        @{ Valor = 'la-fuerza-datos' }, @{ Valor = 'datos_1.v2' }, @{ Valor = '.github' }, @{ Valor = '...' }, @{ Valor = ('r' * 100) }
    ) {
        Test-NombreGitHub -Valor $Valor -Tipo Repo | Should -BeTrue
    }

    It 'repo inválido: <Nombre>' -ForEach @(
        @{ Nombre = 'punto solo'; Valor = '.' }, @{ Nombre = 'dos puntos solos'; Valor = '..' }
        @{ Nombre = '101 caracteres'; Valor = ('r' * 101) }, @{ Nombre = 'barra'; Valor = '../x' }
        @{ Nombre = 'salto de línea final'; Valor = "datos`n" }, @{ Nombre = 'espacio'; Valor = 'a b' }
        @{ Nombre = 'vacío'; Valor = '' }, @{ Nombre = 'nulo'; Valor = $null }
    ) {
        Test-NombreGitHub -Valor $Valor -Tipo Repo | Should -BeFalse
    }

    It 'rama válida: <Valor>' -ForEach @(
        @{ Valor = 'main' }, @{ Valor = 'feature/uso' }, @{ Valor = 'v1.2_x' }, @{ Valor = ('b' * 255) }
    ) {
        Test-NombreGitHub -Valor $Valor -Tipo Rama | Should -BeTrue
    }

    It 'rama inválida: <Nombre>' -ForEach @(
        @{ Nombre = 'punto como segmento'; Valor = 'a/./b' }, @{ Nombre = 'subir'; Valor = 'a/../b' }
        @{ Nombre = 'dos barras'; Valor = 'a//b' }, @{ Nombre = 'barra al final'; Valor = 'a/' }
        @{ Nombre = 'barra al inicio'; Valor = '/a' }, @{ Nombre = 'guion al inicio'; Valor = '-a' }
        @{ Nombre = '.lock'; Valor = 'a.lock' }, @{ Nombre = 'dos puntos'; Valor = 'a..b' }
        @{ Nombre = '256 caracteres'; Valor = ('b' * 256) }, @{ Nombre = 'salto de línea final'; Valor = "main`n" }
        @{ Nombre = 'punto solo'; Valor = '.' }
    ) {
        Test-NombreGitHub -Valor $Valor -Tipo Rama | Should -BeFalse
    }

    It 'ruta de archivo válida: <Valor>' -ForEach @(
        @{ Valor = 'uso.json' }, @{ Valor = 'carpeta/uso actual.json' }, @{ Valor = ('a' * 255) }
    ) {
        Test-RutaArchivoRepo -Ruta $Valor | Should -BeTrue
    }

    It 'ruta de archivo inválida: <Nombre>' -ForEach @(
        @{ Nombre = 'segmento vacío'; Valor = 'a//b' }, @{ Nombre = 'punto'; Valor = 'a/./b' }
        @{ Nombre = 'subir'; Valor = '../uso.json' }, @{ Nombre = 'almohadilla'; Valor = 'a#b' }
        @{ Nombre = 'por ciento'; Valor = 'a%b' }, @{ Nombre = 'interrogación'; Valor = 'a?b' }
        @{ Nombre = 'barra invertida'; Valor = 'a\b' }, @{ Nombre = 'control'; Valor = "a`tb" }
        @{ Nombre = 'DEL'; Valor = ('a' + [char]0x7F) }, @{ Nombre = '256 caracteres'; Valor = ('a' * 256) }
        @{ Nombre = 'barra al final'; Valor = 'a/' }, @{ Nombre = 'vacía'; Valor = '' }
    ) {
        Test-RutaArchivoRepo -Ruta $Valor | Should -BeFalse
    }

    It 'New-UrlContenidos arma la URL de la API de contenidos' {
        New-UrlContenidos -Dueno 'yo' -Repo 'la-fuerza-datos' -Ruta 'uso.json' -Rama 'main' |
            Should -BeExactly 'https://api.github.com/repos/yo/la-fuerza-datos/contents/uso.json?ref=main'
        New-UrlContenidos -Dueno 'yo' -Repo 'datos' -Ruta 'carpeta/uso actual.json' -Rama 'rama/x' |
            Should -BeExactly 'https://api.github.com/repos/yo/datos/contents/carpeta/uso%20actual.json?ref=rama%2Fx'
    }

    It 'New-UrlContenidos rechaza nombres inválidos' {
        { New-UrlContenidos -Dueno 'yo@evil.com' -Repo 'x' -Ruta 'uso.json' -Rama 'main' } | Should -Throw '*Dueño*'
        { New-UrlContenidos -Dueno 'yo' -Repo '..' -Ruta 'uso.json' -Rama 'main' } | Should -Throw '*Repo*'
        { New-UrlContenidos -Dueno 'yo' -Repo 'x' -Ruta 'uso.json' -Rama 'a//b' } | Should -Throw '*Rama*'
        { New-UrlContenidos -Dueno 'yo' -Repo 'x' -Ruta '../uso.json' -Rama 'main' } | Should -Throw '*Ruta*'
    }

    It 'New-UrlRepo arma la URL del repo' {
        New-UrlRepo -Dueno 'yo' -Repo 'la-fuerza-datos' | Should -BeExactly 'https://api.github.com/repos/yo/la-fuerza-datos'
    }

    It 'New-UrlRepo no acepta una barra en el repo (no es una rama)' {
        { New-UrlRepo -Dueno 'yo' -Repo 'a/b' } | Should -Throw '*Repo*'
    }

    It 'New-UrlRepo rechaza nombres inválidos' {
        { New-UrlRepo -Dueno 'yo_x' -Repo 'datos' } | Should -Throw '*Dueño*'
        { New-UrlRepo -Dueno 'yo' -Repo '.' } | Should -Throw '*Repo*'
    }
}

Describe 'Configuración de Claude Code (statusLine)' {
    BeforeAll {
        $script:Ruta = 'C:\Users\Ana Pérez\AppData\Local\LaFuerza\LineaDeEstado.ps1'
        $script:RutaPs = 'C:\Windows\System32\WindowsPowerShell\v1.0\powershell.exe'
        $script:Comando = New-ComandoLineaEstado -RutaScript $Ruta -RutaPowerShell $RutaPs
    }

    It 'arma el comando con la ruta completa de powershell.exe, barras normales y comillas' {
        $Comando | Should -BeExactly '"C:/Windows/System32/WindowsPowerShell/v1.0/powershell.exe" -NoProfile -ExecutionPolicy Bypass -File "C:/Users/Ana Pérez/AppData/Local/LaFuerza/LineaDeEstado.ps1"'
    }

    It 'por defecto usa la ruta de Windows PowerShell 5.1 bajo SystemRoot' {
        Get-RutaWindowsPowerShell -SystemRoot 'D:\Win' | Should -BeExactly 'D:\Win\System32\WindowsPowerShell\v1.0\powershell.exe'
        Get-RutaWindowsPowerShell -SystemRoot '' | Should -BeExactly 'C:\Windows\System32\WindowsPowerShell\v1.0\powershell.exe'
    }

    It 'rechaza rutas que un shell podría interpretar: <Nombre>' -ForEach @(
        @{ Nombre = 'dólar'; Valor = 'C:\Users\a$b\LineaDeEstado.ps1' }
        @{ Nombre = 'comilla invertida'; Valor = 'C:\Users\a`b\LineaDeEstado.ps1' }
        @{ Nombre = 'comilla doble'; Valor = 'C:\Users\a"b\LineaDeEstado.ps1' }
        @{ Nombre = 'por ciento'; Valor = 'C:\Users\%USERNAME%\LineaDeEstado.ps1' }
        @{ Nombre = 'salto de línea'; Valor = "C:\Users\a`nb\LineaDeEstado.ps1" }
    ) {
        { New-ComandoLineaEstado -RutaScript $Valor -RutaPowerShell $RutaPs } | Should -Throw
        { New-ComandoLineaEstado -RutaScript $Ruta -RutaPowerShell $Valor } | Should -Throw
    }

    It 'reconoce estados ausente / propia / ajena' {
        Get-EstadoLineaEstado -Configuracion ([pscustomobject]@{ theme = 'dark' }) | Should -Be 'ausente'
        $propia = [pscustomobject]@{ statusLine = [pscustomobject]@{ type = 'command'; command = $Comando } }
        Get-EstadoLineaEstado -Configuracion $propia | Should -Be 'propia'
        $ajena = [pscustomobject]@{ statusLine = [pscustomobject]@{ type = 'command'; command = 'bash ~/.claude/linea.sh' } }
        Get-EstadoLineaEstado -Configuracion $ajena | Should -Be 'ajena'
    }

    It 'reconoce como propia la forma vieja (barras invertidas, powershell por PATH)' {
        $vieja = 'powershell -NoProfile -ExecutionPolicy Bypass -File "C:\Users\ana\AppData\Local\LaFuerza\LineaDeEstado.ps1"'
        Get-EstadoLineaEstado -Configuracion ([pscustomobject]@{ statusLine = [pscustomobject]@{ command = $vieja } }) | Should -Be 'propia'
    }

    It 'agrega statusLine sin tocar lo demás' {
        $cfg = '{"theme":"dark","permissions":{"allow":["Bash(git status)"],"deny":[]},"env":{"A":"1"},"hooks":{"PreToolUse":[{"matcher":"Bash","hooks":[{"type":"command","command":"x"}]}]}}' | ConvertFrom-Json
        $nueva = Set-LineaEstadoEnConfiguracion -Configuracion $cfg -Comando $Comando
        $json = ConvertTo-JsonConfiguracion -Configuracion $nueva
        $json | Should -BeLike '*C:/Users/Ana P*rez/AppData/Local/LaFuerza/LineaDeEstado.ps1*'
        $vuelta = $json | ConvertFrom-Json
        $vuelta.statusLine.type | Should -Be 'command'
        $vuelta.statusLine.command | Should -BeExactly $Comando
        $vuelta.theme | Should -Be 'dark'
        @($vuelta.permissions.allow)[0] | Should -Be 'Bash(git status)'
        @($vuelta.permissions.deny).Count | Should -Be 0
        $vuelta.hooks.PreToolUse[0].hooks[0].command | Should -Be 'x'
    }

    It 'reemplaza una statusLine existente' {
        $cfg = [pscustomobject]@{ statusLine = [pscustomobject]@{ type = 'command'; command = 'vieja'; padding = 0 } }
        $nueva = Set-LineaEstadoEnConfiguracion -Configuracion $cfg -Comando $Comando
        $nueva.statusLine.command | Should -BeExactly $Comando
    }

    It 'quita solo la statusLine' {
        $cfg = [pscustomobject]@{ theme = 'dark'; statusLine = [pscustomobject]@{ type = 'command'; command = $Comando } }
        $nueva = Remove-LineaEstadoDeConfiguracion -Configuracion $cfg
        $nueva.PSObject.Properties.Name | Should -Be @('theme')
    }
}

Describe 'Pendientes de publicación' {
    It 'Test-UsoJsonValido acepta el formato del contrato y rechaza lo demás' {
        Test-UsoJsonValido '{"version":1,"semana":null,"sesion":null,"actualizado":1738420000}' | Should -BeTrue
        Test-UsoJsonValido '{"version":2,"semana":null,"sesion":null,"actualizado":1738420000}' | Should -BeFalse
        Test-UsoJsonValido '{"version":1}' | Should -BeFalse
        Test-UsoJsonValido '{roto' | Should -BeFalse
        Test-UsoJsonValido '' | Should -BeFalse
        Test-UsoJsonValido ('{"version":1,"actualizado":1,"x":"' + ('a' * 5000) + '"}') | Should -BeFalse
    }

    It 'Test-UsoJsonValido acepta hasta 4096 bytes exactos' {
        $base = '{"version":1,"actualizado":1,"x":""}'
        $justo = $base.Replace('""', '"' + ('a' * (4096 - $base.Length)) + '"')
        [Text.Encoding]::UTF8.GetByteCount($justo) | Should -Be 4096
        Test-UsoJsonValido $justo | Should -BeTrue
        Test-UsoJsonValido ($justo.Replace('"a', '"aa')) | Should -BeFalse
    }

    It 'Test-UsoJsonValido exige actualizado dentro del rango del celular' {
        Test-UsoJsonValido '{"version":1,"actualizado":253402300799}' | Should -BeTrue
        Test-UsoJsonValido '{"version":1,"actualizado":253402300800}' | Should -BeFalse
        Test-UsoJsonValido '{"version":1,"actualizado":-1}' | Should -BeFalse
    }

    It 'Select-UsoMasReciente elige el de actualizado mayor e ignora los inválidos' {
        $viejo = '{"version":1,"semana":null,"sesion":null,"actualizado":100}'
        $nuevo = '{"version":1,"semana":null,"sesion":null,"actualizado":200}'
        Select-UsoMasReciente -Textos @($viejo, '{roto', $nuevo, $null) | Should -BeExactly $nuevo
        Select-UsoMasReciente -Textos @('{roto') | Should -BeNullOrEmpty
        Select-UsoMasReciente -Textos @() | Should -BeNullOrEmpty
    }

    It 'Select-UsoMasReciente acepta actualizado = 0 (límite inferior del celular)' {
        $cero = '{"version":1,"semana":null,"sesion":null,"actualizado":0}'
        Select-UsoMasReciente -Textos @($cero) | Should -BeExactly $cero
    }

    It 'Select-UsoMasReciente ante un empate se queda con el primero' {
        $a = '{"version":1,"semana":null,"sesion":null,"actualizado":100}'
        $b = '{"version":1,"semana":null,"sesion":null,"actualizado":100,"x":1}'
        Select-UsoMasReciente -Textos @($a, $b) | Should -BeExactly $a
    }
}

Describe 'Read-UsoPendiente (tope y limpieza de pendientes)' {
    BeforeEach {
        $script:Carpeta = Join-Path $TestDrive ([guid]::NewGuid().ToString('N'))
        $null = New-Item -ItemType Directory -Path $Carpeta
        function script:Nuevo-Pendiente([string]$Texto, [int]$SegundosAtras = 0) {
            $ruta = Join-Path $Carpeta ('pendiente-{0}.json' -f [guid]::NewGuid().ToString('N'))
            [IO.File]::WriteAllText($ruta, $Texto)
            (Get-Item -LiteralPath $ruta).LastWriteTimeUtc = [DateTime]::UtcNow.AddSeconds(-$SegundosAtras)
            return $ruta
        }
    }

    It 'devuelve el más reciente y borra todos' {
        $null = Nuevo-Pendiente '{"version":1,"actualizado":100}' 10
        $null = Nuevo-Pendiente '{"version":1,"actualizado":200}' 5
        $null = Nuevo-Pendiente '{roto' 1
        Read-UsoPendiente -Carpeta $Carpeta | Should -BeExactly '{"version":1,"actualizado":200}'
        @(Get-ChildItem -LiteralPath $Carpeta -Filter 'pendiente-*.json').Count | Should -Be 0
    }

    It 'no lee pendientes de más de 8 KiB (pero los borra)' {
        $null = Nuevo-Pendiente ('{"version":1,"actualizado":300,"x":"' + ('a' * 9000) + '"}')
        $null = Nuevo-Pendiente '{"version":1,"actualizado":100}' 5
        Read-UsoPendiente -Carpeta $Carpeta | Should -BeExactly '{"version":1,"actualizado":100}'
        @(Get-ChildItem -LiteralPath $Carpeta -Filter 'pendiente-*.json').Count | Should -Be 0
    }

    It 'lee como máximo los N más recientes' {
        $null = Nuevo-Pendiente '{"version":1,"actualizado":999}' 100
        $null = Nuevo-Pendiente '{"version":1,"actualizado":100}' 2
        $null = Nuevo-Pendiente '{"version":1,"actualizado":101}' 1
        Read-UsoPendiente -Carpeta $Carpeta -MaximoArchivos 2 | Should -BeExactly '{"version":1,"actualizado":101}'
        @(Get-ChildItem -LiteralPath $Carpeta -Filter 'pendiente-*.json').Count | Should -Be 0
    }

    It 'por defecto lee hasta 20 pendientes' {
        $null = Nuevo-Pendiente '{"version":1,"actualizado":999}' 100
        $null = Nuevo-Pendiente '{"version":1,"actualizado":100}' 2
        $null = Nuevo-Pendiente '{"version":1,"actualizado":101}' 1
        Read-UsoPendiente -Carpeta $Carpeta | Should -BeExactly '{"version":1,"actualizado":999}'
    }

    It 'devuelve null si no hay pendientes o la carpeta no existe' {
        Read-UsoPendiente -Carpeta $Carpeta | Should -BeNullOrEmpty
        Read-UsoPendiente -Carpeta (Join-Path $Carpeta 'no-existe') | Should -BeNullOrEmpty
    }
}

Describe 'Read-TextoLimitado (tope de stdin)' {
    It 'devuelve el texto si cabe en el tope' {
        Read-TextoLimitado -Lector (New-Object IO.StringReader('hola')) -Maximo 4 | Should -BeExactly 'hola'
        Read-TextoLimitado -Lector (New-Object IO.StringReader('')) -Maximo 4 | Should -BeExactly ''
    }
    It 'por defecto el tope es 1 MiB exacto' {
        $texto = 'x' * 1048576
        (Read-TextoLimitado -Lector (New-Object IO.StringReader($texto))).Length | Should -Be 1048576
        Read-TextoLimitado -Lector (New-Object IO.StringReader($texto + 'x')) | Should -BeNullOrEmpty
    }

    It 'devuelve null si se pasa del tope' {
        Read-TextoLimitado -Lector (New-Object IO.StringReader('holas')) -Maximo 4 | Should -BeNullOrEmpty
    }
    It 'lee textos más largos que su búfer interno' {
        $texto = 'x' * 100000
        Read-TextoLimitado -Lector (New-Object IO.StringReader($texto)) -Maximo 100000 | Should -BeExactly $texto
    }
}

Describe 'Ajustes y registro (archivos en TestDrive)' {
    BeforeEach {
        $carpeta = Join-Path $TestDrive ([guid]::NewGuid().ToString('N'))
        $null = New-Item -ItemType Directory -Path $carpeta
        $script:Rutas = [pscustomobject]@{
            Datos = $carpeta; Ajustes = Join-Path $carpeta 'ajustes.json'; Registro = Join-Path $carpeta 'registro.txt'
        }
    }

    It 'usa valores por defecto si no hay ajustes' {
        $a = Get-AjustesLaFuerza $Rutas
        $a.Dueno | Should -BeNullOrEmpty
        $a.Repo | Should -Be 'la-fuerza-datos'
        $a.Rama | Should -Be 'main'
        $a.Ruta | Should -Be 'uso.json'
        $a.Colores | Should -BeTrue
        $a.LatidoSegundos | Should -Be 1800
    }

    It 'lee colores desactivados y latido propio' {
        Set-Content -LiteralPath $Rutas.Ajustes -Value '{"dueno":"yo","colores":false,"latidoMinutos":10}' -Encoding UTF8
        $a = Get-AjustesLaFuerza $Rutas
        $a.Dueno | Should -Be 'yo'
        $a.Colores | Should -BeFalse
        $a.LatidoSegundos | Should -Be 600
    }

    It 'usa el valor por defecto si el texto está vacío o el latido es 0' {
        Set-Content -LiteralPath $Rutas.Ajustes -Value '{"repo":"","rama":"","latidoMinutos":0}' -Encoding UTF8
        $a = Get-AjustesLaFuerza $Rutas
        $a.Repo | Should -Be 'la-fuerza-datos'
        $a.Rama | Should -Be 'main'
        $a.LatidoSegundos | Should -Be 1800
    }

    It 'acepta un latido de 1 minuto' {
        Set-Content -LiteralPath $Rutas.Ajustes -Value '{"latidoMinutos":1}' -Encoding UTF8
        (Get-AjustesLaFuerza $Rutas).LatidoSegundos | Should -Be 60
    }

    It 'Read-ArchivoJson ignora archivos demasiado grandes' {
        $ruta = Join-Path $Rutas.Datos 'grande.json'
        [IO.File]::WriteAllText($ruta, '{"x":"' + ('a' * 70000) + '"}')
        Read-ArchivoJson $ruta | Should -BeNullOrEmpty
        [IO.File]::WriteAllText($ruta, '{"x":"a"}')
        (Read-ArchivoJson $ruta).x | Should -Be 'a'
    }

    It 'Write-ArchivoTextoAtomico crea, reemplaza, escribe UTF-8 sin BOM y no deja temporales' {
        $ruta = Join-Path $Rutas.Datos 'sub/archivo.json'
        Write-ArchivoTextoAtomico $ruta 'uno ñ'
        [IO.File]::ReadAllText($ruta) | Should -BeExactly 'uno ñ'
        Write-ArchivoTextoAtomico $ruta 'dos'
        $bytes = [IO.File]::ReadAllBytes($ruta)
        [Text.Encoding]::UTF8.GetString($bytes) | Should -BeExactly 'dos'
        $bytes[0] | Should -Not -Be 0xEF
        @(Get-ChildItem -LiteralPath (Split-Path -Parent $ruta)).Name | Should -Be @('archivo.json')
    }

    It 'tolera ajustes corruptos' {
        Set-Content -LiteralPath $Rutas.Ajustes -Value '{no es json' -Encoding UTF8
        (Get-AjustesLaFuerza $Rutas).Colores | Should -BeTrue
    }

    It 'el registro tapa secretos' {
        Write-Registro -Rutas $Rutas -Mensaje ('fallo con gh' + 'p_ABCDEF123456 y github' + '_pat_11XYZ_abc')
        $texto = Get-Content -LiteralPath $Rutas.Registro -Raw
        $texto | Should -Not -Match 'ABCDEF123456'
        $texto | Should -Not -Match '11XYZ_abc'
        $texto | Should -Match 'ghp_\*\*\*\*'
    }

    It 'el registro rota al pasar el máximo' {
        Write-Registro -Rutas $Rutas -Mensaje ('x' * 500) -MaximoBytes 100
        Write-Registro -Rutas $Rutas -Mensaje 'segunda' -MaximoBytes 100
        Test-Path (Join-Path $Rutas.Datos 'registro.1.txt') | Should -BeTrue
        (Get-Content -LiteralPath $Rutas.Registro -Raw) | Should -Match 'segunda'
        (Get-Content -LiteralPath $Rutas.Registro -Raw) | Should -Not -Match 'xxxx'
    }
}

Describe 'LineaDeEstado.ps1 de punta a punta (proceso aparte)' {
    It 'imprime una línea con acentos y sale con 0' {
        $reinicio = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds() + 7800
        $r = Invoke-Linea ('{"model":{"display_name":"Opus"},"rate_limits":{"five_hour":{"used_percentage":23.5,"resets_at":' + $reinicio + '}}}')
        $r.Codigo | Should -Be 0
        $r.Salida | Should -Match '^Opus · .*Sesión .*23%.*\(2 h (9|10) min\)\r?\n$'
    }

    It 'con JSON roto imprime algo mínimo y sale con 0' {
        $r = Invoke-Linea '{esto no es json'
        $r.Codigo | Should -Be 0
        $r.Salida.Trim() | Should -Be 'Claude · uso: sin datos aún'
    }

    It 'sin configurar no crea estado ni pendientes' {
        $null = Invoke-Linea '{"rate_limits":{"seven_day":{"used_percentage":5,"resets_at":4102444800}}}'
        @(Get-ChildItem -Path $TestDrive -Recurse -Filter 'pendiente-*.json').Count | Should -Be 0
        @(Get-ChildItem -Path $TestDrive -Recurse -Filter 'estado.json').Count | Should -Be 0
    }
}

Describe 'LineaDeEstado.ps1 configurado (lanza el publicador)' {
    It 'guarda estado, deja pendiente y el publicador lo consume y registra el resultado' {
        $appdata = Join-Path $TestDrive 'appdata'
        $datos = Join-Path $appdata 'LaFuerza'
        $null = New-Item -ItemType Directory -Path $datos -Force
        Set-Content -LiteralPath (Join-Path $datos 'ajustes.json') -Value '{"dueno":"alguien","repo":"la-fuerza-datos","rama":"main","ruta":"uso.json"}'
        # Token falso e indescifrable: el publicador debe fallar con elegancia, sin red.
        Set-Content -LiteralPath (Join-Path $datos 'token.dat') -Value 'no-es-un-token-cifrado'
        $r = Invoke-Linea '{"rate_limits":{"seven_day":{"used_percentage":41.2,"resets_at":4102444800}}}'
        $r.Codigo | Should -Be 0
        $estado = Get-Content -LiteralPath (Join-Path $datos 'estado.json') -Raw | ConvertFrom-Json
        $estado.semana | Should -Be 41
        $registro = Join-Path $datos 'registro.txt'
        $limite = (Get-Date).AddSeconds(20)
        while (-not (Test-Path $registro) -and (Get-Date) -lt $limite) { Start-Sleep -Milliseconds 200 }
        $texto = Get-Content -LiteralPath $registro -Raw
        $texto | Should -Match 'ERROR al publicar'
        $texto | Should -Not -Match 'no-es-un-token'
        $texto | Should -Not -Match "'no"
        $texto | Should -Match 'token\.dat'
        @(Get-ChildItem -LiteralPath $datos -Filter 'pendiente-*.json').Count | Should -Be 0
        # Tras el fallo, el estado conserva la huella pero adelanta el latido (reintento en ~5 min).
        # (En Linux el publicador hereda stdout y la prueba ya lo esperó; en Windows no lo hereda.)
        Start-Sleep -Milliseconds 300
        $estado2 = Get-Content -LiteralPath (Join-Path $datos 'estado.json') -Raw | ConvertFrom-Json
        $estado2.semana | Should -Be 41
        $estado2.ultimaPublicacion | Should -BeLessThan ([DateTimeOffset]::UtcNow.ToUnixTimeSeconds() - 1000)
    }
}

Describe 'settings.json: edición neutra (ida y vuelta verificada)' {
    BeforeAll {
        $script:Cmd = New-ComandoLineaEstado -RutaScript 'C:\Users\ana\AppData\Local\LaFuerza\LineaDeEstado.ps1' -RutaPowerShell 'C:\Windows\System32\WindowsPowerShell\v1.0\powershell.exe'
    }

    It 'agrega la statusLine y deja el resto igual' {
        $original = '{"theme":"dark","n":1.5,"m":3,"b":true,"z":null,"lista":[1,"dos",{"tres":3}],"env":{"A":"1"}}'
        $nuevo = New-TextoConfiguracion -TextoOriginal $original -Comando $Cmd
        $o = $nuevo | ConvertFrom-Json
        $o.statusLine.command | Should -BeExactly $Cmd
        $o.statusLine.type | Should -Be 'command'
        $o.env.A | Should -Be '1'
        @($o.lista).Count | Should -Be 3
    }

    It 'parte de un objeto vacío si no había settings.json' {
        $o = (New-TextoConfiguracion -TextoOriginal '' -Comando $Cmd) | ConvertFrom-Json
        $o.statusLine.command | Should -BeExactly $Cmd
    }

    It 'quita la statusLine con -Comando nulo' {
        $original = '{"theme":"dark","statusLine":{"type":"command","command":"x"}}'
        $o = (New-TextoConfiguracion -TextoOriginal $original -Comando $null) | ConvertFrom-Json
        $o.PSObject.Properties.Name | Should -Be @('theme')
    }

    It 'aborta sin devolver texto si la ida y vuelta no es neutra (entero mayor que Int64)' {
        { New-TextoConfiguracion -TextoOriginal '{"grande":12345678901234567890}' -Comando $Cmd } | Should -Throw '*no lo toco*'
    }

    It 'aborta si settings.json no es un objeto JSON' {
        { New-TextoConfiguracion -TextoOriginal '[1,2]' -Comando $Cmd } | Should -Throw
        { New-TextoConfiguracion -TextoOriginal '{roto' -Comando $Cmd } | Should -Throw
    }

    It 'Test-JsonEquivalente compara en profundidad' {
        $a = '{"x":[1,{"y":"Z"}],"w":2.5}' | ConvertFrom-Json
        Test-JsonEquivalente ('{"x":[1,{"y":"Z"}],"w":2.5}' | ConvertFrom-Json) $a | Should -BeTrue
        Test-JsonEquivalente ('{"x":[1,{"y":"z"}],"w":2.5}' | ConvertFrom-Json) $a | Should -BeFalse
        Test-JsonEquivalente ('{"x":[1],"w":2.5}' | ConvertFrom-Json) $a | Should -BeFalse
        Test-JsonEquivalente ('{"x":[1,{"y":"Z"}],"w":2.6}' | ConvertFrom-Json) $a | Should -BeFalse
        Test-JsonEquivalente ('{"x":[1,{"y":"Z"}],"W":2.5}' | ConvertFrom-Json) $a | Should -BeFalse
        Test-JsonEquivalente ('{"x":[1,{"y":"Z"}],"w":2.5,"v":0}' | ConvertFrom-Json) $a | Should -BeFalse
        Test-JsonEquivalente ('{"x":["1",{"y":"Z"}],"w":2.5}' | ConvertFrom-Json) $a | Should -BeFalse
        Test-JsonEquivalente ('{"x":[true,{"y":"Z"}],"w":2.5}' | ConvertFrom-Json) $a | Should -BeFalse
        Test-JsonEquivalente $null $null | Should -BeTrue
        Test-JsonEquivalente $null 0 | Should -BeFalse
    }

    It 'Test-JsonEquivalente distingue textos que solo difieren en caracteres invisibles (comparación ordinal)' {
        $a = [pscustomobject]@{ k = 'abc' }
        $b = [pscustomobject]@{ k = ('a' + [char]0x200B + 'bc') }
        Test-JsonEquivalente $a $b | Should -BeFalse
        $c = New-Object PSObject; $c | Add-Member -NotePropertyName ('k' + [char]0x200B) -NotePropertyValue 'abc'
        Test-JsonEquivalente $a $c | Should -BeFalse
        Test-JsonEquivalente $a $c -IgnorarEnRaiz @('k') | Should -BeFalse
    }

    It 'Test-CambioSoloLineaEstado compara el comando de forma ordinal' {
        $antes = '{"a":1}' | ConvertFrom-Json
        $raro = [pscustomobject]@{ a = 1; statusLine = [pscustomobject]@{ command = ($Cmd + [char]0x200B) } }
        Test-CambioSoloLineaEstado -Antes $antes -Despues $raro -Comando $Cmd | Should -BeFalse
    }

    It 'Test-JsonEquivalente compara enteros grandes exactamente (no como double)' {
        Test-JsonEquivalente ([long]9007199254740993) ([long]9007199254740992) | Should -BeFalse
        Test-JsonEquivalente ([long]9007199254740993) ([long]9007199254740993) | Should -BeTrue
    }

    It 'Test-JsonEquivalente trata una fecha convertida (pwsh 7) como no neutra' {
        $fecha = [datetime]::new(2025, 1, 1)
        Test-JsonEquivalente $fecha $fecha | Should -BeFalse
    }

    It 'preserva fechas ISO como texto o aborta (nunca las reescribe en otro formato)' {
        $original = '{"vence":"2025-01-01T00:00:00.000Z"}'
        $resultado = $null
        try { $resultado = New-TextoConfiguracion -TextoOriginal $original -Comando $Cmd } catch { $resultado = 'abortado' }
        if ($resultado -ne 'abortado') { $resultado | Should -BeLike '*"2025-01-01T00:00:00.000Z"*' }
    }

    It 'Test-CambioSoloLineaEstado detecta cambios fuera de statusLine' {
        $antes = '{"a":1}' | ConvertFrom-Json
        $bien = ('{"a":1,"statusLine":{"command":' + (ConvertTo-Json $Cmd) + '}}') | ConvertFrom-Json
        $mal = ('{"a":2,"statusLine":{"command":' + (ConvertTo-Json $Cmd) + '}}') | ConvertFrom-Json
        Test-CambioSoloLineaEstado -Antes $antes -Despues $bien -Comando $Cmd | Should -BeTrue
        Test-CambioSoloLineaEstado -Antes $antes -Despues $mal -Comando $Cmd | Should -BeFalse
        Test-CambioSoloLineaEstado -Antes $antes -Despues $bien -Comando 'otro' | Should -BeFalse
        Test-CambioSoloLineaEstado -Antes $bien -Despues $antes -Comando $null | Should -BeTrue
        Test-CambioSoloLineaEstado -Antes $bien -Despues $bien -Comando $null | Should -BeFalse
    }

    It 'Select-RespaldosSobrantes conserva los 5 más recientes' {
        $nombres = 1..7 | ForEach-Object { 'settings.json.respaldo-lafuerza-2025010{0}-000000-000' -f $_ }
        $sobran = Select-RespaldosSobrantes -Nombres $nombres
        $sobran | Should -Be @('settings.json.respaldo-lafuerza-20250102-000000-000', 'settings.json.respaldo-lafuerza-20250101-000000-000')
        @(Select-RespaldosSobrantes -Nombres $nombres[0..4]).Count | Should -Be 0
        @(Select-RespaldosSobrantes -Nombres $nombres -Conservar 6).Count | Should -Be 1
    }
}

Describe 'Token y permisos (mínimo privilegio)' {
    It 'Test-FormatoTokenPc acepta un token fine-grained' {
        Test-FormatoTokenPc -Token ('github' + '_pat_' + ('A1b2_' * 15)) | Should -BeNullOrEmpty
    }
    It 'Test-FormatoTokenPc pide al menos 40 caracteres' {
        # 'github_pat_' son 11 caracteres: 11 + 28 = 39 (corto), 11 + 29 = 40 (vale).
        Test-FormatoTokenPc -Token ('github' + '_pat_' + ('A' * 28)) | Should -BeLike '*corto*'
        Test-FormatoTokenPc -Token ('github' + '_pat_' + ('A' * 29)) | Should -BeNullOrEmpty
    }

    It 'Test-FormatoTokenPc rechaza <Nombre>' -ForEach @(
        @{ Nombre = 'un token clásico'; Token = ('gh' + 'p_' + ('F' * 36)); Motivo = '*clásico*' }
        @{ Nombre = 'un token de OAuth'; Token = ('gh' + 'o_' + ('F' * 36)); Motivo = '*fine-grained*' }
        @{ Nombre = 'un token corto'; Token = ('github' + '_pat_' + 'abc'); Motivo = '*corto*' }
        @{ Nombre = 'texto con espacios'; Token = ('github' + '_pat_' + ('A' * 30) + ' x'); Motivo = '*' }
        @{ Nombre = 'vacío'; Token = ''; Motivo = '*' }
    ) {
        Test-FormatoTokenPc -Token $Token | Should -BeLike $Motivo
    }

    It 'Get-ValorCabecera busca sin distinguir mayúsculas y une listas' {
        $h = New-Object 'System.Collections.Generic.Dictionary[string,string]'
        $h['X-OAuth-Scopes'] = 'repo, gist'
        Get-ValorCabecera -Cabeceras $h -Nombre 'x-oauth-scopes' | Should -BeExactly 'repo, gist'
        Get-ValorCabecera -Cabeceras @{ 'x-oauth-scopes' = [string[]]@('repo', 'gist') } -Nombre 'X-OAuth-Scopes' | Should -BeExactly 'repo,gist'
        Get-ValorCabecera -Cabeceras @{} -Nombre 'X-OAuth-Scopes' | Should -BeNullOrEmpty
        Get-ValorCabecera -Cabeceras $null -Nombre 'X-OAuth-Scopes' | Should -BeNullOrEmpty
    }

    Context 'Test-PermisosRepo' {
        BeforeAll {
            function script:Repo($Privado = $true, $Push = $true, $Admin = $false) {
                [pscustomobject]@{ private = $Privado; permissions = [pscustomobject]@{ push = $Push; admin = $Admin; pull = $true } }
            }
        }

        It 'acepta repo privado con push y token fine-grained' {
            $r = Test-PermisosRepo -Repo (Repo) -Cabeceras @{}
            @($r.Errores).Count | Should -Be 0
            @($r.Avisos).Count | Should -Be 0
        }

        It 'rechaza un token clásico (trae X-OAuth-Scopes)' {
            $r = Test-PermisosRepo -Repo (Repo) -Cabeceras @{ 'X-OAuth-Scopes' = 'repo' }
            ($r.Errores -join ' ') | Should -BeLike '*clásico*'
        }

        It 'no confunde una cabecera X-OAuth-Scopes vacía con un token clásico' {
            @((Test-PermisosRepo -Repo (Repo) -Cabeceras @{ 'X-OAuth-Scopes' = '' }).Errores).Count | Should -Be 0
        }

        It 'rechaza un repo público o sin campo private' {
            ((Test-PermisosRepo -Repo (Repo -Privado $false) -Cabeceras @{}).Errores -join ' ') | Should -BeLike '*PÚBLICO*'
            @((Test-PermisosRepo -Repo ([pscustomobject]@{ permissions = [pscustomobject]@{ push = $true } }) -Cabeceras @{}).Errores).Count | Should -Be 1
        }

        It 'rechaza private como texto ("true") en vez de booleano' {
            @((Test-PermisosRepo -Repo ([pscustomobject]@{ private = 'true'; permissions = [pscustomobject]@{ push = $true } }) -Cabeceras @{}).Errores).Count |
                Should -Be 1
        }

        It 'rechaza si no puede escribir' {
            ((Test-PermisosRepo -Repo (Repo -Push $false) -Cabeceras @{}).Errores -join ' ') | Should -BeLike '*escribir*'
            @((Test-PermisosRepo -Repo ([pscustomobject]@{ private = $true }) -Cabeceras @{}).Errores).Count | Should -Be 1
        }

        It 'avisa (sin rechazar) si GitHub informa admin=true' {
            $r = Test-PermisosRepo -Repo (Repo -Admin $true) -Cabeceras @{}
            @($r.Errores).Count | Should -Be 0
            ($r.Avisos -join ' ') | Should -BeLike '*administra*'
        }

        It 'rechaza una respuesta que no es un objeto' {
            @((Test-PermisosRepo -Repo $null -Cabeceras @{}).Errores).Count | Should -BeGreaterThan 0
        }
    }

    It 'Read-TokenCifrado no repite el contenido de token.dat en el error' {
        $ruta = Join-Path $TestDrive 'token.dat'
        Set-Content -LiteralPath $ruta -Value 'gizmo-secreto-en-claro'
        $mensaje = ''
        try { $null = Read-TokenCifrado $ruta } catch { $mensaje = $_.Exception.Message }
        $mensaje | Should -BeLike '*token.dat*'
        $mensaje | Should -Not -BeLike '*gizmo*'
        $mensaje | Should -Not -Match "'gi"
    }
}

Describe 'Comprobación diaria de privacidad (Publicar.ps1)' {
    It 'comprueba si no hay caché, si pasó un día o si la última vez no era apto' {
        Test-DebeComprobarPrivacidad -Cache $null -Ahora 1000 | Should -BeTrue
        Test-DebeComprobarPrivacidad -Cache ([pscustomobject]@{}) -Ahora 1000 | Should -BeTrue
        $apto = New-CachePrivacidad -Ahora 1000 -Apto $true -Motivo ''
        Test-DebeComprobarPrivacidad -Cache $apto -Ahora (1000 + 86399) | Should -BeFalse
        Test-DebeComprobarPrivacidad -Cache $apto -Ahora (1000 + 86400) | Should -BeTrue
        Test-DebeComprobarPrivacidad -Cache $apto -Ahora 999 | Should -BeTrue
        Test-DebeComprobarPrivacidad -Cache (New-CachePrivacidad -Ahora 1000 -Apto $false -Motivo 'público') -Ahora 1001 | Should -BeTrue
    }

    It 'la caché sobrevive a una ida y vuelta por JSON' {
        $c = (New-CachePrivacidad -Ahora 1000 -Apto $true -Motivo '') | ConvertTo-Json | ConvertFrom-Json
        Test-DebeComprobarPrivacidad -Cache $c -Ahora 1001 | Should -BeFalse
        $c.apto | Should -BeTrue
    }

    It 'Get-RutasLaFuerza incluye la caché de privacidad' {
        (Get-RutasLaFuerza).Privacidad | Should -BeLike '*LaFuerza*repo.json'
    }
}

Describe 'Ejecutable de PowerShell (ruta completa, no PATH)' {
    It 'en Windows usa powershell.exe de System32 si existe' {
        $exe = Join-Path $TestDrive 'Win/System32/WindowsPowerShell/v1.0/powershell.exe'
        $null = New-Item -ItemType File -Path $exe -Force
        $raiz = Join-Path $TestDrive 'Win'
        Select-EjecutablePowerShell -EsWindows $true -SystemRoot $raiz -Actual '/x/pwsh' |
            Should -BeExactly (Get-RutaWindowsPowerShell -SystemRoot $raiz)
    }
    It 'fuera de Windows usa el ejecutable actual aunque exista powershell.exe' {
        $raiz = Join-Path $TestDrive 'Win2'
        $null = New-Item -ItemType File -Path (Join-Path $raiz 'System32/WindowsPowerShell/v1.0/powershell.exe') -Force
        Select-EjecutablePowerShell -EsWindows $false -SystemRoot $raiz -Actual '/x/pwsh' | Should -BeExactly '/x/pwsh'
    }

    It 'si no es Windows o no existe, usa el ejecutable actual' {
        Select-EjecutablePowerShell -EsWindows $false -SystemRoot 'C:\Windows' -Actual '/x/pwsh' | Should -BeExactly '/x/pwsh'
        Select-EjecutablePowerShell -EsWindows $true -SystemRoot (Join-Path $TestDrive 'no-existe') -Actual '/x/pwsh' | Should -BeExactly '/x/pwsh'
    }
}

Describe 'LineaDeEstado.ps1 con stdin enorme' {
    It 'pasado 1 MiB imprime la línea mínima y sale con 0' {
        $r = Invoke-Linea ('{"model":{"display_name":"' + ('a' * 1100000) + '"}}')
        $r.Codigo | Should -Be 0
        $r.Salida.Trim() | Should -BeExactly 'Claude'
    }
}
