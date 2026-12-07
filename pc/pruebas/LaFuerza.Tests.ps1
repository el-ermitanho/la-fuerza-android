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
        $p.StandardInput.BaseStream.Write($bytes, 0, $bytes.Length)
        $p.StandardInput.Close()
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
}

Describe 'Hide-Secretos' {
    It 'tapa <Prefijo>' -ForEach @(
        @{ Prefijo = 'github_pat_'; Token = 'github_pat_11ABCDEFG0123456789_abcdefXYZ' }
        @{ Prefijo = 'ghp_'; Token = 'ghp_aBcDeF0123456789aBcDeF0123456789abcd' }
        @{ Prefijo = 'sk-ant-'; Token = 'sk-ant-api03-AbC_dEf-123456' }
    ) {
        $r = Hide-Secretos -Texto "Error con Authorization: Bearer $Token al publicar"
        $r | Should -Not -BeLike "*$Token*"
        $r | Should -BeLike "*$Prefijo***** al publicar"
    }
    It 'tapa varios secretos en el mismo texto' {
        $r = Hide-Secretos -Texto 'a ghp_xxxxxxxx b sk-ant-yyyy c'
        $r | Should -BeExactly 'a ghp_**** b sk-ant-**** c'
    }
    It 'deja intacto el texto sin secretos y acepta null' {
        Hide-Secretos -Texto 'PUT 200 semana 41' | Should -BeExactly 'PUT 200 semana 41'
        Hide-Secretos -Texto $null | Should -BeExactly ''
    }
}

Describe 'Direcciones y nombres' {
    It 'Test-NombreGitHub valida dueño/repo/rama' {
        Test-NombreGitHub -Valor 'mi-usuario_1' | Should -BeTrue
        Test-NombreGitHub -Valor 'la-fuerza-datos' | Should -BeTrue
        Test-NombreGitHub -Valor 'feature/uso' -PermitirBarra | Should -BeTrue
        Test-NombreGitHub -Valor '../x' | Should -BeFalse
        Test-NombreGitHub -Valor 'a b' | Should -BeFalse
        Test-NombreGitHub -Valor '' | Should -BeFalse
        Test-NombreGitHub -Valor 'evil.com/x' | Should -BeFalse
        Test-NombreGitHub -Valor 'a/../b' -PermitirBarra | Should -BeFalse
    }

    It 'New-UrlContenidos arma la URL de la API de contenidos' {
        New-UrlContenidos -Dueno 'yo' -Repo 'la-fuerza-datos' -Ruta 'uso.json' -Rama 'main' |
            Should -BeExactly 'https://api.github.com/repos/yo/la-fuerza-datos/contents/uso.json?ref=main'
        New-UrlContenidos -Dueno 'yo' -Repo 'datos' -Ruta 'carpeta/uso actual.json' -Rama 'rama/x' |
            Should -BeExactly 'https://api.github.com/repos/yo/datos/contents/carpeta/uso%20actual.json?ref=rama%2Fx'
    }

    It 'New-UrlContenidos rechaza nombres inválidos' {
        { New-UrlContenidos -Dueno 'yo@evil.com' -Repo 'x' -Ruta 'uso.json' -Rama 'main' } | Should -Throw
        { New-UrlContenidos -Dueno 'yo' -Repo 'x' -Ruta '../uso.json' -Rama 'main' } | Should -Throw
    }
}

Describe 'Configuración de Claude Code (statusLine)' {
    BeforeAll {
        $script:Ruta = 'C:\Users\Ana Pérez\AppData\Local\LaFuerza\LineaDeEstado.ps1'
        $script:Comando = New-ComandoLineaEstado -RutaScript $Ruta
    }

    It 'arma el comando con comillas alrededor de la ruta' {
        $Comando | Should -BeExactly 'powershell -NoProfile -ExecutionPolicy Bypass -File "C:\Users\Ana Pérez\AppData\Local\LaFuerza\LineaDeEstado.ps1"'
    }

    It 'reconoce estados ausente / propia / ajena' {
        Get-EstadoLineaEstado -Configuracion ([pscustomobject]@{ theme = 'dark' }) | Should -Be 'ausente'
        $propia = [pscustomobject]@{ statusLine = [pscustomobject]@{ type = 'command'; command = $Comando } }
        Get-EstadoLineaEstado -Configuracion $propia | Should -Be 'propia'
        $ajena = [pscustomobject]@{ statusLine = [pscustomobject]@{ type = 'command'; command = 'bash ~/.claude/linea.sh' } }
        Get-EstadoLineaEstado -Configuracion $ajena | Should -Be 'ajena'
    }

    It 'agrega statusLine sin tocar lo demás y escapa las barras en JSON' {
        $cfg = '{"theme":"dark","permissions":{"allow":["Bash(git status)"],"deny":[]},"env":{"A":"1"},"hooks":{"PreToolUse":[{"matcher":"Bash","hooks":[{"type":"command","command":"x"}]}]}}' | ConvertFrom-Json
        $nueva = Set-LineaEstadoEnConfiguracion -Configuracion $cfg -Comando $Comando
        $json = ConvertTo-JsonConfiguracion -Configuracion $nueva
        $json | Should -BeLike '*C:\\Users\\Ana P*rez\\AppData\\Local\\LaFuerza\\LineaDeEstado.ps1*'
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

    It 'Select-UsoMasReciente elige el de actualizado mayor e ignora los inválidos' {
        $viejo = '{"version":1,"semana":null,"sesion":null,"actualizado":100}'
        $nuevo = '{"version":1,"semana":null,"sesion":null,"actualizado":200}'
        Select-UsoMasReciente -Textos @($viejo, '{roto', $nuevo, $null) | Should -BeExactly $nuevo
        Select-UsoMasReciente -Textos @('{roto') | Should -BeNullOrEmpty
        Select-UsoMasReciente -Textos @() | Should -BeNullOrEmpty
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

    It 'tolera ajustes corruptos' {
        Set-Content -LiteralPath $Rutas.Ajustes -Value '{no es json' -Encoding UTF8
        (Get-AjustesLaFuerza $Rutas).Colores | Should -BeTrue
    }

    It 'el registro tapa secretos' {
        Write-Registro -Rutas $Rutas -Mensaje 'fallo con ghp_ABCDEF123456 y github_pat_11XYZ_abc'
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
        @(Get-ChildItem -LiteralPath $datos -Filter 'pendiente-*.json').Count | Should -Be 0
        # Tras el fallo, el estado conserva la huella pero adelanta el latido (reintento en ~5 min).
        # (En Linux el publicador hereda stdout y la prueba ya lo esperó; en Windows no lo hereda.)
        Start-Sleep -Milliseconds 300
        $estado2 = Get-Content -LiteralPath (Join-Path $datos 'estado.json') -Raw | ConvertFrom-Json
        $estado2.semana | Should -Be 41
        $estado2.ultimaPublicacion | Should -BeLessThan ([DateTimeOffset]::UtcNow.ToUnixTimeSeconds() - 1000)
    }
}
